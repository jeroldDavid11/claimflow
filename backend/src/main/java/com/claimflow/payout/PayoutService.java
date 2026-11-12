package com.claimflow.payout;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimService;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.claim.ListScope;
import com.claimflow.common.IncompleteException;
import com.claimflow.common.InvalidStateException;
import com.claimflow.common.NotFoundException;
import com.claimflow.common.Problem;
import com.claimflow.email.EmailService;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.history.HistoryAction;
import com.claimflow.history.HistoryEntry;
import com.claimflow.security.CurrentUser;
import com.claimflow.security.Role;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/// Payout rules. Every access check is made here, not only in the front end.
///
/// - The agent who owns a completed claim requests payouts on it, and sees, saves, submits and deletes them.
/// - The claims team and report readers see every submitted payout; only the claims team decides, document by
///   document and then on the payout.
/// - Drafts are only ever shown to their owner.
@Service
@RequiredArgsConstructor
public class PayoutService {

    /// Statuses never shown to the owner.
    static final Set<PayoutStatus> HIDDEN_FROM_OWNER = Set.of(PayoutStatus.DRAFT_DELETED);

    /// Statuses never shown to anyone else: drafts belong to their owner only.
    static final Set<PayoutStatus> HIDDEN_FROM_ALL = Set.of(PayoutStatus.DRAFT, PayoutStatus.DRAFT_DELETED);

    /// Statuses in which the owner may change and submit the payout.
    public static final Set<PayoutStatus> EDITABLE = Set.of(PayoutStatus.DRAFT, PayoutStatus.REWORK);

    /// Statuses whose amounts count against the claim's amount claimed.
    static final Set<PayoutStatus> COMMITTED = Set.of(PayoutStatus.UNDER_REVIEW, PayoutStatus.REWORK,
            PayoutStatus.ACCEPTED);

    /// Payout database access.
    private final PayoutRepository payoutRepository;

    /// Claim database access.
    private final ClaimRepository claimRepository;

    /// History database access.
    private final ActionHistoryRepository historyRepository;

    /// Sends (logs) the workflow emails.
    private final EmailService emailService;

    /// The clock (Brisbane time), replaceable in tests.
    private final Clock clock;

    /// Lists payouts for the signed-in user.
    ///
    /// @param user   the signed-in user
    /// @param scope  the user's own payouts, or every submitted payout
    /// @param status only this status, or `null`
    /// @return the payouts, newest change first
    /// @throws AccessDeniedException when an agent asks for every payout
    @Transactional(readOnly = true)
    public List<PayoutSummary> list(CurrentUser user, ListScope scope, PayoutStatus status) {
        List<Payout> payouts = switch (scope) {
            case MINE -> listMine(user.username(), status);
            case ALL -> listAll(user, status);
        };
        return summaries(payouts);
    }

    /// Lists the payouts on one claim that the user may see.
    ///
    /// @param user    the signed-in user
    /// @param claimId the claim ID
    /// @return the payouts, newest first
    /// @throws NotFoundException when the user may not see the claim
    @Transactional(readOnly = true)
    public List<PayoutSummary> listForClaim(CurrentUser user, long claimId) {
        Claim claim = findVisibleClaim(user, claimId);
        return payoutRepository.findByClaimIdOrderByCreatedOnDesc(claim.getId()).stream()
                .filter(payout -> canSee(user, payout))
                .map(payout -> PayoutSummary.from(payout, claim))
                .toList();
    }

    /// Returns one payout.
    ///
    /// @param user the signed-in user
    /// @param id   the payout ID
    /// @return the payout with its claim, the user's rights, its problems and its history
    /// @throws NotFoundException when there is no such payout or the user may not see it
    @Transactional(readOnly = true)
    public PayoutDetail get(CurrentUser user, long id) {
        return detail(findVisible(user, id), user);
    }

    /// Starts a new draft payout on the user's own completed claim.
    ///
    /// @param user    the signed-in user (the claim's owner)
    /// @param claimId the claim ID
    /// @param form    what has been filled in so far
    /// @return the new payout, with its reference number
    /// @throws NotFoundException     when the user may not see the claim
    /// @throws AccessDeniedException when the user does not own the claim
    /// @throws InvalidStateException when the claim is not completed
    @Transactional
    public PayoutDetail create(CurrentUser user, long claimId, PayoutForm form) {
        Claim claim = findVisibleClaim(user, claimId);
        if (!ClaimService.isOwner(user, claim)) {
            throw new AccessDeniedException("Only the agent who lodged a claim can request payouts on it");
        }
        if (claim.getStatus() != ClaimStatus.COMPLETED) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), "request a payout on");
        }
        Instant now = clock.instant();
        Payout payout = new Payout();
        payout.setClaimId(claim.getId());
        payout.setStatus(PayoutStatus.DRAFT);
        payout.setCreatedBy(user.username());
        payout.setCreatedOn(now);
        payout.setModifiedOn(now);
        apply(form, payout);
        payout = payoutRepository.saveAndFlush(payout);
        payout.setRefNo(String.format(Locale.ROOT, "PO-%06d", payout.getId()));
        record(payout, HistoryAction.CREATED, null, user);
        return detail(payout, user);
    }

    /// Saves changes to the user's own draft or rework payout.
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the payout ID
    /// @param form the form
    /// @return the saved payout
    /// @throws NotFoundException     when the user may not see it
    /// @throws AccessDeniedException when the user is not the owner
    /// @throws InvalidStateException when it is not a draft or rework
    @Transactional
    public PayoutDetail save(CurrentUser user, long id, PayoutForm form) {
        Payout payout = findEditable(user, id, "save");
        apply(form, payout);
        payout.setModifiedOn(clock.instant());
        record(payout, HistoryAction.SAVED, null, user);
        return detail(payout, user);
    }

    /// Submits the user's own payout for review, after checking every step again (including that no document is
    /// still "not accepted": the agent replaces it by uploading a new file, which makes it undecided again).
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the payout ID
    /// @return the submitted payout
    /// @throws IncompleteException   when something is missing (nothing is changed)
    /// @throws NotFoundException     when the user may not see it
    /// @throws AccessDeniedException when the user is not the owner
    /// @throws InvalidStateException when it is not a draft or rework
    @Transactional
    public PayoutDetail submit(CurrentUser user, long id) {
        Payout payout = findEditable(user, id, "submit");
        Claim claim = claimOf(payout);
        List<Problem> problems = PayoutValidator.check(payout, today(), remaining(payout, claim));
        if (!problems.isEmpty()) {
            throw new IncompleteException(problems);
        }
        HistoryAction action = payout.getStatus() == PayoutStatus.REWORK
                ? HistoryAction.RESUBMITTED : HistoryAction.SUBMITTED;
        Instant now = clock.instant();
        payout.setStatus(PayoutStatus.UNDER_REVIEW);
        payout.setSubmittedOn(now);
        payout.setModifiedOn(now);
        record(payout, action, null, user);
        emailService.send(EmailService.CLAIMS_TEAM, "Payout " + payout.getRefNo() + " (claim " + claim.getRefNo()
                + ") " + action.getLabel().toLowerCase(Locale.ROOT) + " for review");
        return detail(payout, user);
    }

    /// Records the claims team's decision on one document of a payout under review.
    ///
    /// @param user         the signed-in user (claims team)
    /// @param id           the payout ID
    /// @param documentType the document
    /// @param decision     accepted or not accepted
    /// @return the payout after the decision
    /// @throws NotFoundException     when the user may not see the payout, or it has no such document
    /// @throws AccessDeniedException when the user is not in the claims team
    /// @throws InvalidStateException when the payout is not under review
    @Transactional
    public PayoutDetail decideDocument(CurrentUser user, long id, PayoutDocType documentType,
            DocumentDecision decision) {
        Payout payout = findDecidable(user, id, "decide on a document of");
        List<PayoutDocument> documents = payout.getDocuments();
        int index = -1;
        for (int i = 0; i < documents.size(); i++) {
            if (documents.get(i).documentType() == documentType) {
                index = i;
            }
        }
        if (index < 0) {
            throw new NotFoundException("Document " + documentType + " of payout", id);
        }
        Instant now = clock.instant();
        documents.set(index, new PayoutDocument(documentType, decision, user.username(), now));
        payout.setModifiedOn(now);
        record(payout, decision.getAction(), documentType.getLabel(), user);
        return detail(payout, user);
    }

    /// Records the claims team's decision on a payout under review and tells the agent.
    ///
    /// @param user    the signed-in user (claims team)
    /// @param id      the payout ID
    /// @param request the decision and comment
    /// @return the payout after the decision
    /// @throws NotFoundException     when the user may not see it
    /// @throws AccessDeniedException when the user is not in the claims team
    /// @throws InvalidStateException when it is not under review
    /// @throws IncompleteException   when rework or cancel has no comment, or accept has documents not accepted
    @Transactional
    public PayoutDetail decide(CurrentUser user, long id, PayoutDecisionRequest request) {
        Payout payout = findDecidable(user, id, "decide on");
        PayoutDecision decision = request.decision();
        String comments = clean(request.comments());
        if (decision.isCommentRequired() && comments == null) {
            throw new IncompleteException(List.of(new Problem(PayoutValidator.STEP_DECISION, "comments",
                    "Add a comment saying why.")));
        }
        if (decision == PayoutDecision.ACCEPT) {
            List<Problem> problems = PayoutValidator.checkAccept(payout);
            if (!problems.isEmpty()) {
                throw new IncompleteException(problems);
            }
        }
        if (decision == PayoutDecision.REWORK) {
            payout.setReworkCount(payout.getReworkCount() + 1);
        }
        payout.setStatus(decision.getNewStatus());
        payout.setModifiedOn(clock.instant());
        record(payout, decision.getAction(), comments, user);
        emailService.send(payout.getCreatedBy(), "Payout " + payout.getRefNo() + ": "
                + decision.getAction().getLabel().toLowerCase(Locale.ROOT));
        return detail(payout, user);
    }

    /// Deletes the user's own draft payout (kept as `DRAFT_DELETED` and never shown again).
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the payout ID
    /// @throws NotFoundException     when the user may not see it
    /// @throws AccessDeniedException when the user is not the owner
    /// @throws InvalidStateException when it is not a draft
    @Transactional
    public void delete(CurrentUser user, long id) {
        Payout payout = findOwned(user, id);
        if (payout.getStatus() != PayoutStatus.DRAFT) {
            throw new InvalidStateException(payout.getRefNo(), payout.getStatus(), "delete");
        }
        payout.setStatus(PayoutStatus.DRAFT_DELETED);
        payout.setModifiedOn(clock.instant());
        record(payout, HistoryAction.DRAFT_DELETED, null, user);
    }

    /// Whether the user may see a payout: their own (unless deleted), or any submitted one for the claims team
    /// and report readers.
    ///
    /// @param user   the signed-in user
    /// @param payout the payout
    /// @return `true` when the user may see it
    public static boolean canSee(CurrentUser user, Payout payout) {
        if (isOwner(user, payout)) {
            return !HIDDEN_FROM_OWNER.contains(payout.getStatus());
        }
        return user.role().isSeesAllClaims() && !HIDDEN_FROM_ALL.contains(payout.getStatus());
    }

    /// How much of the claim's amount claimed is left for this payout, after the claim's other submitted,
    /// rework and accepted payouts.
    ///
    /// @param payout the payout (not counted against itself)
    /// @param claim  its claim
    /// @return what is left (may be negative if the claim was over-committed)
    BigDecimal remaining(Payout payout, Claim claim) {
        BigDecimal claimed = claim.getAmountClaimed() == null ? BigDecimal.ZERO : claim.getAmountClaimed();
        BigDecimal committed = payoutRepository.findByClaimIdAndStatusIn(claim.getId(), COMMITTED).stream()
                .filter(other -> !other.getId().equals(payout.getId()))
                .map(Payout::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return claimed.subtract(committed);
    }

    /// The user's own payouts.
    ///
    /// @param username the owner
    /// @param status   only this status, or `null`
    /// @return the payouts
    private List<Payout> listMine(String username, PayoutStatus status) {
        if (status == null) {
            return payoutRepository.findByCreatedByAndStatusNotInOrderByModifiedOnDesc(username, HIDDEN_FROM_OWNER);
        }
        if (HIDDEN_FROM_OWNER.contains(status)) {
            return List.of();
        }
        return payoutRepository.findByCreatedByAndStatusOrderByModifiedOnDesc(username, status);
    }

    /// Every submitted payout.
    ///
    /// @param user   the signed-in user (must be allowed to see everything)
    /// @param status only this status, or `null`
    /// @return the payouts
    private List<Payout> listAll(CurrentUser user, PayoutStatus status) {
        if (!user.role().isSeesAllClaims()) {
            throw new AccessDeniedException("Only the claims team and report readers can see all payouts");
        }
        if (status == null) {
            return payoutRepository.findByStatusNotInOrderByModifiedOnDesc(HIDDEN_FROM_ALL);
        }
        if (HIDDEN_FROM_ALL.contains(status)) {
            return List.of();
        }
        return payoutRepository.findByStatusOrderByModifiedOnDesc(status);
    }

    /// Builds list rows, loading the payouts' claims in one query.
    ///
    /// @param payouts the payouts
    /// @return the list rows
    private List<PayoutSummary> summaries(List<Payout> payouts) {
        Set<Long> claimIds = payouts.stream().map(Payout::getClaimId).collect(Collectors.toSet());
        Map<Long, Claim> claims = claimRepository.findAllById(claimIds).stream()
                .collect(Collectors.toMap(Claim::getId, Function.identity()));
        return payouts.stream().map(payout -> PayoutSummary.from(payout, claims.get(payout.getClaimId()))).toList();
    }

    /// Whether the user owns a payout.
    ///
    /// @param user   the signed-in user
    /// @param payout the payout
    /// @return `true` when the user requested it
    public static boolean isOwner(CurrentUser user, Payout payout) {
        return user.role() == Role.AGENT && user.username().equals(payout.getCreatedBy());
    }

    /// Loads a claim the user may see.
    ///
    /// @param user    the signed-in user
    /// @param claimId the claim ID
    /// @return the claim
    /// @throws NotFoundException when there is no such claim or the user may not see it
    private Claim findVisibleClaim(CurrentUser user, long claimId) {
        return claimRepository.findById(claimId)
                .filter(claim -> ClaimService.canSee(user, claim))
                .orElseThrow(() -> new NotFoundException("Claim", claimId));
    }

    /// Loads a payout's claim.
    ///
    /// @param payout the payout
    /// @return its claim
    private Claim claimOf(Payout payout) {
        return claimRepository.findById(payout.getClaimId())
                .orElseThrow(() -> new NotFoundException("Claim", payout.getClaimId()));
    }

    /// Loads a payout the user may see.
    ///
    /// @param user the signed-in user
    /// @param id   the payout ID
    /// @return the payout
    /// @throws NotFoundException when there is no such payout or the user may not see it
    private Payout findVisible(CurrentUser user, long id) {
        return payoutRepository.findById(id)
                .filter(payout -> canSee(user, payout))
                .orElseThrow(() -> new NotFoundException("Payout", id));
    }

    /// Loads a payout the user owns.
    ///
    /// @param user the signed-in user
    /// @param id   the payout ID
    /// @return the payout
    /// @throws AccessDeniedException when the user may see it but does not own it
    private Payout findOwned(CurrentUser user, long id) {
        Payout payout = findVisible(user, id);
        if (!isOwner(user, payout)) {
            throw new AccessDeniedException("Only the agent who requested a payout can change it");
        }
        return payout;
    }

    /// Loads a payout the user owns and may still change.
    ///
    /// @param user   the signed-in user
    /// @param id     the payout ID
    /// @param change the change being made, for the error message
    /// @return the payout
    /// @throws InvalidStateException when it is not a draft or rework
    private Payout findEditable(CurrentUser user, long id, String change) {
        Payout payout = findOwned(user, id);
        if (!EDITABLE.contains(payout.getStatus())) {
            throw new InvalidStateException(payout.getRefNo(), payout.getStatus(), change);
        }
        return payout;
    }

    /// Loads a payout under review that the user (claims team) may decide on.
    ///
    /// @param user   the signed-in user
    /// @param id     the payout ID
    /// @param change the change being made, for the error message
    /// @return the payout
    /// @throws AccessDeniedException when the user is not in the claims team
    /// @throws InvalidStateException when it is not under review
    private Payout findDecidable(CurrentUser user, long id, String change) {
        Payout payout = findVisible(user, id);
        if (user.role() != Role.CLAIMS_TEAM) {
            throw new AccessDeniedException("Only the claims team decides on payouts");
        }
        if (payout.getStatus() != PayoutStatus.UNDER_REVIEW) {
            throw new InvalidStateException(payout.getRefNo(), payout.getStatus(), change);
        }
        return payout;
    }

    /// Copies the form onto the payout. Documents are left alone: they follow the uploaded files.
    ///
    /// @param form   the form
    /// @param payout the payout
    private static void apply(PayoutForm form, Payout payout) {
        payout.setPayoutType(form.payoutType());
        payout.setPayeeName(clean(form.payeeName()));
        String reference = clean(form.reference());
        payout.setReference(reference == null ? null : reference.toUpperCase(Locale.ROOT));
        payout.setAmount(form.amount());
        payout.setDueDate(form.dueDate());
        payout.setBsb(normaliseBsb(form.bsb()));
        payout.setAccountNumber(clean(form.accountNumber()));
        payout.setDeclarationPayeeChecked(Boolean.TRUE.equals(form.declarationPayeeChecked()));
    }

    /// Writes a history row for a change to a payout.
    ///
    /// @param payout   the payout
    /// @param action   what was done
    /// @param comments the comment, or `null`
    /// @param user     who did it
    private void record(Payout payout, HistoryAction action, String comments, CurrentUser user) {
        ActionHistory history = new ActionHistory();
        history.setClaimId(payout.getClaimId());
        history.setPayoutId(payout.getId());
        history.setAction(action);
        history.setComments(comments);
        history.setActionedBy(user.username());
        history.setActionedOn(payout.getModifiedOn());
        historyRepository.save(history);
    }

    /// Builds the form view of a payout for the user.
    ///
    /// @param payout the payout
    /// @param user   the signed-in user
    /// @return the payout with its claim, the user's rights, its problems and its history
    private PayoutDetail detail(Payout payout, CurrentUser user) {
        Claim claim = claimOf(payout);
        boolean owner = isOwner(user, payout);
        boolean editable = owner && EDITABLE.contains(payout.getStatus());
        BigDecimal remaining = remaining(payout, claim);
        List<Problem> problems = editable ? PayoutValidator.check(payout, today(), remaining) : List.of();
        List<HistoryEntry> history = historyRepository.findByPayoutIdOrderByActionedOnDescIdDesc(payout.getId())
                .stream().map(HistoryEntry::from).toList();
        return new PayoutDetail(payout.getId(), payout.getRefNo(), claim.getId(), claim.getRefNo(),
                claim.getClaimantName(), claim.getAmountClaimed(), remaining, payout.getStatus(),
                payout.getStatus().getLabel(), payout.getPayoutType(), payout.getPayeeName(), payout.getReference(),
                payout.getAmount(), payout.getDueDate(), payout.getBsb(), payout.getAccountNumber(),
                payout.isDeclarationPayeeChecked(),
                payout.getDocuments().stream().map(PayoutDetail.DocumentView::from).toList(),
                payout.getReworkCount(), payout.getCreatedBy(), payout.getCreatedOn(), payout.getModifiedOn(),
                payout.getSubmittedOn(), editable, owner && payout.getStatus() == PayoutStatus.DRAFT,
                user.role() == Role.CLAIMS_TEAM && payout.getStatus() == PayoutStatus.UNDER_REVIEW, problems,
                history);
    }

    /// Today's date in Brisbane.
    ///
    /// @return today
    private LocalDate today() {
        return LocalDate.now(clock);
    }

    /// Writes a BSB as `123-456`; blank becomes `null`.
    ///
    /// @param value the BSB as typed
    /// @return the BSB with its dash, or `null`
    static String normaliseBsb(String value) {
        String digits = clean(value);
        if (digits == null) {
            return null;
        }
        digits = digits.replace("-", "");
        // Anything other than 6 digits is kept as typed; the submit check reports it
        return digits.length() == 6 ? digits.substring(0, 3) + "-" + digits.substring(3) : digits;
    }

    /// Trims text; blank text becomes `null`.
    ///
    /// @param value the text, or `null`
    /// @return the trimmed text, or `null`
    static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }
}
