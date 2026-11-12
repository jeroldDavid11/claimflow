package com.claimflow.file;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimService;
import com.claimflow.claim.RequiredDocument;
import com.claimflow.common.BadRequestException;
import com.claimflow.common.IncompleteException;
import com.claimflow.common.InvalidStateException;
import com.claimflow.common.NotFoundException;
import com.claimflow.common.Problem;
import com.claimflow.config.AppProperties;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.history.HistoryAction;
import com.claimflow.payout.Payout;
import com.claimflow.payout.PayoutDocType;
import com.claimflow.payout.PayoutDocument;
import com.claimflow.payout.PayoutRepository;
import com.claimflow.payout.PayoutService;
import com.claimflow.security.CurrentUser;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/// Document uploads for claims and payouts, with the owner-only rules:
///
/// - Only the agent who owns the claim (or payout) uploads and removes files, and only while it is Draft or Rework.
/// - Everyone who may see the claim (or payout) may list and download its files; nobody else learns they exist.
/// - Files are checked by their content (PDF, JPG or PNG), size and name. A removed file is kept, marked inactive.
/// - A document counts as provided while it has at least one active file. For payouts, a new file makes the
///   document undecided again, because the claims team must look at the new file.
/// - Every upload, download and removal is written to the history.
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    /// The step of the claim form with the documents.
    static final int CLAIM_DOCUMENTS_STEP = 4;

    /// The step of the payout form with the documents.
    static final int PAYOUT_DOCUMENTS_STEP = 2;

    /// The longest file name kept.
    static final int MAX_NAME_LENGTH = 100;

    /// File metadata database access.
    private final DocumentFileRepository fileRepository;

    /// File bytes database access.
    private final FileContentRepository contentRepository;

    /// Claim database access.
    private final ClaimRepository claimRepository;

    /// Payout database access.
    private final PayoutRepository payoutRepository;

    /// History database access.
    private final ActionHistoryRepository historyRepository;

    /// The application settings (upload limits).
    private final AppProperties properties;

    /// The clock (Brisbane time), replaceable in tests.
    private final Clock clock;

    /// Lists a claim's files.
    ///
    /// @param user    the signed-in user
    /// @param claimId the claim
    /// @return the files, oldest first
    /// @throws NotFoundException when the user may not see the claim
    @Transactional(readOnly = true)
    public List<FileInfo> listForClaim(CurrentUser user, long claimId) {
        Claim claim = visibleClaim(user, claimId);
        boolean canRemove = canChange(user, claim);
        return fileRepository.findByClaimIdAndPayoutIdIsNullAndActiveTrueOrderByUploadedOnAscIdAsc(claim.getId())
                .stream().map(file -> FileInfo.from(file, canRemove)).toList();
    }

    /// Lists a payout's files.
    ///
    /// @param user     the signed-in user
    /// @param payoutId the payout
    /// @return the files, oldest first
    /// @throws NotFoundException when the user may not see the payout
    @Transactional(readOnly = true)
    public List<FileInfo> listForPayout(CurrentUser user, long payoutId) {
        Payout payout = visiblePayout(user, payoutId);
        boolean canRemove = canChange(user, payout);
        return fileRepository.findByPayoutIdAndActiveTrueOrderByUploadedOnAscIdAsc(payout.getId())
                .stream().map(file -> FileInfo.from(file, canRemove)).toList();
    }

    /// Uploads a file for one of a claim's required documents.
    ///
    /// @param user         the signed-in user (the claim's owner)
    /// @param claimId      the claim
    /// @param documentType the `RequiredDocument` code
    /// @param upload       the file
    /// @return the stored file
    /// @throws NotFoundException     when the user may not see the claim
    /// @throws AccessDeniedException when the user does not own it
    /// @throws InvalidStateException when it is not a draft or rework
    /// @throws BadRequestException   when the document code is unknown
    /// @throws IncompleteException   when the document is not needed, has too many files, or the file is refused
    @Transactional
    public FileInfo uploadForClaim(CurrentUser user, long claimId, String documentType, MultipartFile upload) {
        Claim claim = visibleClaim(user, claimId);
        if (!ClaimService.isOwner(user, claim)) {
            throw new AccessDeniedException("Only the agent who lodged a claim can upload its documents");
        }
        if (!ClaimService.EDITABLE.contains(claim.getStatus())) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), "upload documents to");
        }
        RequiredDocument document = parse(RequiredDocument.class, documentType);
        if (claim.getClaimType() == null) {
            throw refused(CLAIM_DOCUMENTS_STEP, document.name(), "Choose and save the claim type first.");
        }
        if (!RequiredDocument.forType(claim.getClaimType()).contains(document)) {
            throw refused(CLAIM_DOCUMENTS_STEP, document.name(), "\"" + document.getLabel()
                    + "\" is not needed for a " + claim.getClaimType().getLabel() + " claim.");
        }
        long existing = fileRepository.countByClaimIdAndPayoutIdIsNullAndDocumentTypeAndActiveTrue(claim.getId(),
                document.name());
        checkCount(existing, CLAIM_DOCUMENTS_STEP, document.name());
        DocumentFile file = store(user, claim.getId(), null, document.name(), upload, CLAIM_DOCUMENTS_STEP);
        claim.getDocumentsProvided().add(document);
        claim.setModifiedOn(file.getUploadedOn());
        record(file, HistoryAction.FILE_UPLOADED, document.getLabel(), user);
        return FileInfo.from(file, true);
    }

    /// Uploads a file for one of a payout's documents. A new file makes the document undecided again.
    ///
    /// @param user         the signed-in user (the payout's owner)
    /// @param payoutId     the payout
    /// @param documentType the `PayoutDocType` code
    /// @param upload       the file
    /// @return the stored file
    /// @throws NotFoundException     when the user may not see the payout
    /// @throws AccessDeniedException when the user does not own it
    /// @throws InvalidStateException when it is not a draft or rework
    /// @throws BadRequestException   when the document code is unknown
    /// @throws IncompleteException   when the document is not needed, has too many files, or the file is refused
    @Transactional
    public FileInfo uploadForPayout(CurrentUser user, long payoutId, String documentType, MultipartFile upload) {
        Payout payout = visiblePayout(user, payoutId);
        if (!PayoutService.isOwner(user, payout)) {
            throw new AccessDeniedException("Only the agent who requested a payout can upload its documents");
        }
        if (!PayoutService.EDITABLE.contains(payout.getStatus())) {
            throw new InvalidStateException(payout.getRefNo(), payout.getStatus(), "upload documents to");
        }
        PayoutDocType document = parse(PayoutDocType.class, documentType);
        if (payout.getPayoutType() == null) {
            throw refused(PAYOUT_DOCUMENTS_STEP, document.name(), "Choose and save what the payout is for first.");
        }
        if (!PayoutDocType.forType(payout.getPayoutType()).contains(document)) {
            throw refused(PAYOUT_DOCUMENTS_STEP, document.name(), "\"" + document.getLabel()
                    + "\" is not needed for this kind of payout.");
        }
        long existing = fileRepository.countByPayoutIdAndDocumentTypeAndActiveTrue(payout.getId(), document.name());
        checkCount(existing, PAYOUT_DOCUMENTS_STEP, document.name());
        DocumentFile file = store(user, payout.getClaimId(), payout.getId(), document.name(), upload,
                PAYOUT_DOCUMENTS_STEP);
        // A new file means the claims team must decide on this document again
        payout.getDocuments().removeIf(entry -> entry.documentType() == document);
        payout.getDocuments().add(PayoutDocument.undecided(document));
        payout.getDocuments().sort(Comparator.comparing(PayoutDocument::documentType));
        payout.setModifiedOn(file.getUploadedOn());
        record(file, HistoryAction.FILE_UPLOADED, document.getLabel(), user);
        return FileInfo.from(file, true);
    }

    /// Downloads a file the user may see, and records the download.
    ///
    /// @param user   the signed-in user
    /// @param fileId the file
    /// @return the file's name, kind and bytes
    /// @throws NotFoundException when there is no such active file or the user may not see its claim or payout
    @Transactional
    public DownloadedFile download(CurrentUser user, long fileId) {
        DocumentFile file = fileRepository.findById(fileId)
                .filter(DocumentFile::isActive)
                .filter(found -> canSee(user, found))
                .orElseThrow(() -> new NotFoundException("File", fileId));
        FileContent content = contentRepository.findById(file.getContentId())
                .orElseThrow(() -> new NotFoundException("File content", fileId));
        record(file, HistoryAction.FILE_DOWNLOADED, labelOf(file), user);
        return new DownloadedFile(file.getFileName(), file.getContentType(), content.getContent());
    }

    /// Removes a file (it is kept, marked inactive). When the document has no files left, it is no longer
    /// provided.
    ///
    /// @param user   the signed-in user (the owner)
    /// @param fileId the file
    /// @throws NotFoundException     when there is no such active file or the user may not see it
    /// @throws AccessDeniedException when the user does not own its claim or payout
    /// @throws InvalidStateException when the claim or payout is not a draft or rework
    @Transactional
    public void remove(CurrentUser user, long fileId) {
        DocumentFile file = fileRepository.findById(fileId)
                .filter(DocumentFile::isActive)
                .filter(found -> canSee(user, found))
                .orElseThrow(() -> new NotFoundException("File", fileId));
        Instant now = clock.instant();
        if (file.getPayoutId() == null) {
            Claim claim = claimRepository.findById(file.getClaimId()).orElseThrow();
            requireChangeable(user, claim);
            deactivate(file, user, now);
            if (fileRepository.countByClaimIdAndPayoutIdIsNullAndDocumentTypeAndActiveTrue(claim.getId(),
                    file.getDocumentType()) == 0) {
                claim.getDocumentsProvided().remove(RequiredDocument.valueOf(file.getDocumentType()));
            }
            claim.setModifiedOn(now);
        } else {
            Payout payout = payoutRepository.findById(file.getPayoutId()).orElseThrow();
            requireChangeable(user, payout);
            deactivate(file, user, now);
            if (fileRepository.countByPayoutIdAndDocumentTypeAndActiveTrue(payout.getId(),
                    file.getDocumentType()) == 0) {
                payout.getDocuments().removeIf(entry -> entry.documentType().name().equals(file.getDocumentType()));
            }
            payout.setModifiedOn(now);
        }
        record(file, HistoryAction.FILE_REMOVED, labelOf(file), user);
    }

    /// Checks an uploaded file: not empty, not too big, a PDF / JPG / PNG by its content, and a name ending that
    /// matches its content.
    ///
    /// @param content  the file's bytes
    /// @param name     the cleaned-up file name
    /// @param maxBytes the largest size accepted
    /// @return the file's kind
    /// @throws IllegalArgumentException with a message for the user when the file is refused
    static FileKind check(byte[] content, String name, long maxBytes) {
        if (content.length == 0) {
            throw new IllegalArgumentException("The file is empty.");
        }
        if (content.length > maxBytes) {
            throw new IllegalArgumentException("The file is bigger than " + (maxBytes / (1024 * 1024)) + " MB.");
        }
        FileKind kind = FileKind.detect(content)
                .orElseThrow(() -> new IllegalArgumentException("Only PDF, JPG and PNG files can be uploaded."));
        int dot = name.lastIndexOf('.');
        String ending = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!kind.getExtensions().contains(ending)) {
            throw new IllegalArgumentException("The file name does not match its contents (it is a "
                    + kind.name() + " file).");
        }
        return kind;
    }

    /// Cleans up an uploaded file's name: no folders, only letters, digits, spaces and `. _ - ( )`, at most
    /// [#MAX_NAME_LENGTH] characters (keeping the ending).
    ///
    /// @param original the name the browser sent, or `null`
    /// @return the clean name, or `document` when nothing usable is left
    static String cleanName(String original) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("[^A-Za-z0-9 ._()-]", "_").replaceAll("_+", "_").strip();
        name = name.replaceAll("^\\.+", "");
        if (name.isEmpty()) {
            return "document";
        }
        if (name.length() > MAX_NAME_LENGTH) {
            int dot = name.lastIndexOf('.');
            String ending = dot > 0 && name.length() - dot <= 6 ? name.substring(dot) : "";
            name = name.substring(0, MAX_NAME_LENGTH - ending.length()) + ending;
        }
        return name;
    }

    /// Checks and stores an upload.
    ///
    /// @param user         the uploader
    /// @param claimId      the claim
    /// @param payoutId     the payout, or `null`
    /// @param documentType the document code
    /// @param upload       the file
    /// @param step         the form step, for problems
    /// @return the stored file's metadata
    private DocumentFile store(CurrentUser user, Long claimId, Long payoutId, String documentType,
            MultipartFile upload, int step) {
        String name = cleanName(upload.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = upload.getBytes();
        } catch (IOException e) {
            log.atWarn().setCause(e).log("Could not read an uploaded file");
            throw refused(step, documentType, "The file could not be read. Please try again.");
        }
        FileKind kind;
        try {
            kind = check(bytes, name, properties.files().maxSize().toBytes());
        } catch (IllegalArgumentException e) {
            throw refused(step, documentType, e.getMessage());
        }
        FileContent content = new FileContent();
        content.setContent(bytes);
        content = contentRepository.save(content);

        DocumentFile file = new DocumentFile();
        file.setClaimId(claimId);
        file.setPayoutId(payoutId);
        file.setDocumentType(documentType);
        file.setFileName(name);
        file.setContentType(kind.getContentType());
        file.setSizeBytes(bytes.length);
        file.setSha256(sha256(bytes));
        file.setContentId(content.getId());
        file.setActive(true);
        file.setUploadedBy(user.username());
        file.setUploadedOn(clock.instant());
        return fileRepository.save(file);
    }

    /// Refuses another file when the document already has the most allowed.
    ///
    /// @param existing     how many active files it has
    /// @param step         the form step, for problems
    /// @param documentType the document code
    private void checkCount(long existing, int step, String documentType) {
        int max = properties.files().maxPerDocument();
        if (existing >= max) {
            throw refused(step, documentType, "A document can have at most " + max + " files. Remove one first.");
        }
    }

    /// Marks a file removed.
    ///
    /// @param file the file
    /// @param user who removed it
    /// @param now  when
    private static void deactivate(DocumentFile file, CurrentUser user, Instant now) {
        file.setActive(false);
        file.setRemovedBy(user.username());
        file.setRemovedOn(now);
    }

    /// Loads a claim the user may see.
    ///
    /// @param user    the signed-in user
    /// @param claimId the claim
    /// @return the claim
    private Claim visibleClaim(CurrentUser user, long claimId) {
        return claimRepository.findById(claimId).filter(claim -> ClaimService.canSee(user, claim))
                .orElseThrow(() -> new NotFoundException("Claim", claimId));
    }

    /// Loads a payout the user may see.
    ///
    /// @param user     the signed-in user
    /// @param payoutId the payout
    /// @return the payout
    private Payout visiblePayout(CurrentUser user, long payoutId) {
        return payoutRepository.findById(payoutId).filter(payout -> PayoutService.canSee(user, payout))
                .orElseThrow(() -> new NotFoundException("Payout", payoutId));
    }

    /// Whether the user may see a file: they may see its payout, or (for a claim document) its claim.
    ///
    /// @param user the signed-in user
    /// @param file the file
    /// @return `true` when the user may see it
    private boolean canSee(CurrentUser user, DocumentFile file) {
        if (file.getPayoutId() != null) {
            return payoutRepository.findById(file.getPayoutId())
                    .filter(payout -> PayoutService.canSee(user, payout)).isPresent();
        }
        return claimRepository.findById(file.getClaimId())
                .filter(claim -> ClaimService.canSee(user, claim)).isPresent();
    }

    /// Whether the user may change a claim's files: its owner, while it is a draft or rework.
    ///
    /// @param user  the signed-in user
    /// @param claim the claim
    /// @return `true` when they may
    private static boolean canChange(CurrentUser user, Claim claim) {
        return ClaimService.isOwner(user, claim) && ClaimService.EDITABLE.contains(claim.getStatus());
    }

    /// Whether the user may change a payout's files: its owner, while it is a draft or rework.
    ///
    /// @param user   the signed-in user
    /// @param payout the payout
    /// @return `true` when they may
    private static boolean canChange(CurrentUser user, Payout payout) {
        return PayoutService.isOwner(user, payout) && PayoutService.EDITABLE.contains(payout.getStatus());
    }

    /// Refuses a change to a claim's files unless the user owns it and it is a draft or rework.
    ///
    /// @param user  the signed-in user
    /// @param claim the claim
    private static void requireChangeable(CurrentUser user, Claim claim) {
        if (!ClaimService.isOwner(user, claim)) {
            throw new AccessDeniedException("Only the agent who lodged a claim can remove its documents");
        }
        if (!ClaimService.EDITABLE.contains(claim.getStatus())) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), "remove documents from");
        }
    }

    /// Refuses a change to a payout's files unless the user owns it and it is a draft or rework.
    ///
    /// @param user   the signed-in user
    /// @param payout the payout
    private static void requireChangeable(CurrentUser user, Payout payout) {
        if (!PayoutService.isOwner(user, payout)) {
            throw new AccessDeniedException("Only the agent who requested a payout can remove its documents");
        }
        if (!PayoutService.EDITABLE.contains(payout.getStatus())) {
            throw new InvalidStateException(payout.getRefNo(), payout.getStatus(), "remove documents from");
        }
    }

    /// Writes a history row for a file action; the comment names the document and the file.
    ///
    /// @param file     the file
    /// @param action   what was done
    /// @param document the document's label
    /// @param user     who did it
    private void record(DocumentFile file, HistoryAction action, String document, CurrentUser user) {
        ActionHistory history = new ActionHistory();
        history.setClaimId(file.getClaimId());
        history.setPayoutId(file.getPayoutId());
        history.setAction(action);
        history.setComments(document + ": " + file.getFileName());
        history.setActionedBy(user.username());
        history.setActionedOn(clock.instant());
        historyRepository.save(history);
    }

    /// The label of a file's document.
    ///
    /// @param file the file
    /// @return e.g. "Signed claim form"
    private static String labelOf(DocumentFile file) {
        if (file.getPayoutId() != null) {
            return PayoutDocType.valueOf(file.getDocumentType()).getLabel();
        }
        return RequiredDocument.valueOf(file.getDocumentType()).getLabel();
    }

    /// Reads a document code.
    ///
    /// @param type  the enum
    /// @param value the code sent
    /// @param <E>   the enum type
    /// @return the document
    /// @throws BadRequestException when the code is unknown
    static <E extends Enum<E>> E parse(Class<E> type, String value) {
        Optional<E> found = Arrays.stream(type.getEnumConstants()).filter(e -> e.name().equals(value)).findFirst();
        return found.orElseThrow(() -> new BadRequestException("Unknown document " + value));
    }

    /// A 422 problem about a document's upload.
    ///
    /// @param step         the form step
    /// @param documentType the document code
    /// @param message      what is wrong
    /// @return the exception to throw
    private static IncompleteException refused(int step, String documentType, String message) {
        return new IncompleteException(List.of(new Problem(step, "file." + documentType, message)));
    }

    /// The SHA-256 of some bytes, as hex.
    ///
    /// @param bytes the bytes
    /// @return the hash
    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
