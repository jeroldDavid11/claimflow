package com.claimflow.claim;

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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/// Claim rules. Every access check is made here, not only in the front end (hidden buttons are not security).
///
/// - Agents create claims and see, save, submit and delete their own.
/// - The claims team and report readers see every submitted claim; only the claims team decides.
/// - Other people's drafts are never shown to anyone.
@Service
@RequiredArgsConstructor
public class ClaimService {

    /// Statuses never shown in a user's own list.
    static final Set<ClaimStatus> HIDDEN_FROM_OWNER = Set.of(ClaimStatus.DRAFT_DELETED);

    /// Statuses never shown in the all-claims list: drafts belong to their owner only.
    static final Set<ClaimStatus> HIDDEN_FROM_ALL = Set.of(ClaimStatus.DRAFT, ClaimStatus.DRAFT_DELETED);

    /// Statuses in which the owner may change and submit the claim.
    public static final Set<ClaimStatus> EDITABLE = Set.of(ClaimStatus.DRAFT, ClaimStatus.REWORK);

    /// Claim database access.
    private final ClaimRepository claimRepository;

    /// History database access.
    private final ActionHistoryRepository historyRepository;

    /// Sends (logs) the workflow emails.
    private final EmailService emailService;

    /// The clock (Brisbane time), replaceable in tests.
    private final Clock clock;

    /// Lists claims for the signed-in user.
    ///
    /// @param user   the signed-in user
    /// @param scope  the user's own claims, or every submitted claim
    /// @param status only this status, or `null` for every status the scope allows
    /// @return the claims, newest change first
    /// @throws AccessDeniedException when an agent asks for every claim
    @Transactional(readOnly = true)
    public List<ClaimSummary> list(CurrentUser user, ListScope scope, ClaimStatus status) {
        List<Claim> claims = switch (scope) {
            case MINE -> listMine(user.username(), status);
            case ALL -> listAll(user, status);
        };
        return claims.stream().map(ClaimSummary::from).toList();
    }

    /// Returns one claim.
    ///
    /// @param user the signed-in user
    /// @param id   the claim ID
    /// @return the claim with the user's rights, its problems and its history
    /// @throws NotFoundException when there is no such claim or the user may not see it
    @Transactional(readOnly = true)
    public ClaimDetail get(CurrentUser user, long id) {
        return detail(findVisible(user, id), user);
    }

    /// Starts a new draft claim and gives it its reference number.
    ///
    /// @param user the signed-in user (an agent)
    /// @param form what the agent has filled in so far
    /// @return the new claim
    /// @throws AccessDeniedException when the user is not an agent
    @Transactional
    public ClaimDetail create(CurrentUser user, ClaimForm form) {
        if (user.role() != Role.AGENT) {
            throw new AccessDeniedException("Only agents lodge claims");
        }
        Instant now = clock.instant();
        Claim claim = new Claim();
        claim.setStatus(ClaimStatus.DRAFT);
        claim.setCreatedBy(user.username());
        claim.setCreatedOn(now);
        claim.setModifiedOn(now);
        apply(form, claim);
        claim = claimRepository.saveAndFlush(claim);
        claim.setRefNo(String.format(Locale.ROOT, "CF-%06d", claim.getId()));
        record(claim, HistoryAction.CREATED, null, user);
        return detail(claim, user);
    }

    /// Saves changes to the user's own draft or rework claim.
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the claim ID
    /// @param form the form
    /// @return the saved claim
    /// @throws NotFoundException when the user may not see the claim
    /// @throws AccessDeniedException  when the user is not the owner
    /// @throws InvalidStateException    when the claim is not a draft or rework
    @Transactional
    public ClaimDetail save(CurrentUser user, long id, ClaimForm form) {
        Claim claim = findEditable(user, id, "save");
        apply(form, claim);
        claim.setModifiedOn(clock.instant());
        record(claim, HistoryAction.SAVED, null, user);
        return detail(claim, user);
    }

    /// Submits the user's own claim for review, after checking every step again.
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the claim ID
    /// @return the submitted claim
    /// @throws IncompleteException when something is missing (nothing is changed)
    /// @throws NotFoundException   when the user may not see the claim
    /// @throws AccessDeniedException    when the user is not the owner
    /// @throws InvalidStateException      when the claim is not a draft or rework
    @Transactional
    public ClaimDetail submit(CurrentUser user, long id) {
        Claim claim = findEditable(user, id, "submit");
        List<Problem> problems = ClaimValidator.check(claim, today());
        if (!problems.isEmpty()) {
            throw new IncompleteException(problems);
        }
        HistoryAction action = claim.getStatus() == ClaimStatus.REWORK
                ? HistoryAction.RESUBMITTED : HistoryAction.SUBMITTED;
        Instant now = clock.instant();
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        claim.setSubmittedOn(now);
        claim.setModifiedOn(now);
        record(claim, action, null, user);
        String verb = action.getLabel().toLowerCase(Locale.ROOT);
        emailService.send(EmailService.CLAIMS_TEAM, "Claim " + claim.getRefNo() + " " + verb + " for review");
        return detail(claim, user);
    }

    /// Records the claims team's decision on a claim under review and tells the agent.
    ///
    /// @param user    the signed-in user (claims team)
    /// @param id      the claim ID
    /// @param request the decision and comment
    /// @return the claim after the decision
    /// @throws NotFoundException   when the user may not see the claim
    /// @throws AccessDeniedException    when the user is not in the claims team
    /// @throws InvalidStateException      when the claim is not under review
    /// @throws IncompleteException when rework or cancel has no comment
    @Transactional
    public ClaimDetail decide(CurrentUser user, long id, DecisionRequest request) {
        Claim claim = findVisible(user, id);
        if (user.role() != Role.CLAIMS_TEAM) {
            throw new AccessDeniedException("Only the claims team decides on claims");
        }
        if (claim.getStatus() != ClaimStatus.UNDER_REVIEW) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), "decide on");
        }
        Decision decision = request.decision();
        String comments = clean(request.comments());
        if (decision.isCommentRequired() && comments == null) {
            throw new IncompleteException(List.of(new Problem(ClaimValidator.STEP_DECISION, "comments",
                    "Add a comment saying why.")));
        }
        claim.setStatus(decision.getNewStatus());
        claim.setModifiedOn(clock.instant());
        record(claim, decision.getAction(), comments, user);
        emailService.send(claim.getCreatedBy(), "Claim " + claim.getRefNo() + ": "
                + decision.getAction().getLabel().toLowerCase(Locale.ROOT));
        return detail(claim, user);
    }

    /// Deletes the user's own draft (it is kept as `DRAFT_DELETED` and never shown again).
    ///
    /// @param user the signed-in user (the owner)
    /// @param id   the claim ID
    /// @throws NotFoundException when the user may not see the claim
    /// @throws AccessDeniedException  when the user is not the owner
    /// @throws InvalidStateException    when the claim is not a draft
    @Transactional
    public void delete(CurrentUser user, long id) {
        Claim claim = findOwned(user, id);
        if (claim.getStatus() != ClaimStatus.DRAFT) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), "delete");
        }
        claim.setStatus(ClaimStatus.DRAFT_DELETED);
        claim.setModifiedOn(clock.instant());
        record(claim, HistoryAction.DRAFT_DELETED, null, user);
    }

    /// The user's own claims.
    ///
    /// @param username the owner
    /// @param status   only this status, or `null`
    /// @return the claims
    private List<Claim> listMine(String username, ClaimStatus status) {
        if (status == null) {
            return claimRepository.findByCreatedByAndStatusNotInOrderByModifiedOnDesc(username, HIDDEN_FROM_OWNER);
        }
        if (HIDDEN_FROM_OWNER.contains(status)) {
            return List.of();
        }
        return claimRepository.findByCreatedByAndStatusOrderByModifiedOnDesc(username, status);
    }

    /// Every submitted claim.
    ///
    /// @param user   the signed-in user (must be allowed to see all claims)
    /// @param status only this status, or `null`
    /// @return the claims
    private List<Claim> listAll(CurrentUser user, ClaimStatus status) {
        if (!user.role().isSeesAllClaims()) {
            throw new AccessDeniedException("Only the claims team and report readers can see all claims");
        }
        if (status == null) {
            return claimRepository.findByStatusNotInOrderByModifiedOnDesc(HIDDEN_FROM_ALL);
        }
        if (HIDDEN_FROM_ALL.contains(status)) {
            return List.of();
        }
        return claimRepository.findByStatusOrderByModifiedOnDesc(status);
    }

    /// Whether the user may see a claim: their own (unless deleted), or any submitted one for the claims team and
    /// report readers.
    ///
    /// @param user  the signed-in user
    /// @param claim the claim
    /// @return `true` when the user may see it
    public static boolean canSee(CurrentUser user, Claim claim) {
        if (isOwner(user, claim)) {
            return !HIDDEN_FROM_OWNER.contains(claim.getStatus());
        }
        return user.role().isSeesAllClaims() && !HIDDEN_FROM_ALL.contains(claim.getStatus());
    }

    /// Whether the user owns a claim.
    ///
    /// @param user  the signed-in user
    /// @param claim the claim
    /// @return `true` when the user lodged it
    public static boolean isOwner(CurrentUser user, Claim claim) {
        return user.role() == Role.AGENT && user.username().equals(claim.getCreatedBy());
    }

    /// Loads a claim the user may see.
    ///
    /// @param user the signed-in user
    /// @param id   the claim ID
    /// @return the claim
    /// @throws NotFoundException when there is no such claim or the user may not see it
    private Claim findVisible(CurrentUser user, long id) {
        return claimRepository.findById(id)
                .filter(claim -> canSee(user, claim))
                .orElseThrow(() -> new NotFoundException("Claim", id));
    }

    /// Loads a claim the user owns.
    ///
    /// @param user the signed-in user
    /// @param id   the claim ID
    /// @return the claim
    /// @throws NotFoundException when the user may not see it
    /// @throws AccessDeniedException  when the user may see it but does not own it
    private Claim findOwned(CurrentUser user, long id) {
        Claim claim = findVisible(user, id);
        if (!isOwner(user, claim)) {
            throw new AccessDeniedException("Only the agent who lodged a claim can change it");
        }
        return claim;
    }

    /// Loads a claim the user owns and may still change.
    ///
    /// @param user   the signed-in user
    /// @param id     the claim ID
    /// @param change the change being made, for the error message
    /// @return the claim
    /// @throws InvalidStateException when the claim is not a draft or rework
    private Claim findEditable(CurrentUser user, long id, String change) {
        Claim claim = findOwned(user, id);
        if (!EDITABLE.contains(claim.getStatus())) {
            throw new InvalidStateException(claim.getRefNo(), claim.getStatus(), change);
        }
        return claim;
    }

    /// Copies the form onto the claim, trimming text and treating blank text as empty. Documents are left alone:
    /// they follow the uploaded files.
    ///
    /// @param form  the form
    /// @param claim the claim
    private static void apply(ClaimForm form, Claim claim) {
        claim.setClaimType(form.claimType());
        claim.setPolicyNumber(upper(clean(form.policyNumber())));
        claim.setClaimantName(clean(form.claimantName()));
        claim.setClaimantEmail(clean(form.claimantEmail()));
        claim.setClaimantPhone(clean(form.claimantPhone()));
        claim.setIncidentDate(form.incidentDate());
        claim.setDescription(clean(form.description()));
        claim.setAmountClaimed(form.amountClaimed());
        claim.setPoliceReportNumber(clean(form.policeReportNumber()));
        claim.getThirdParties().clear();
        if (form.thirdParties() != null) {
            form.thirdParties().stream()
                    .map(row -> new ThirdParty(clean(row.name()), row.role(), clean(row.phone()), clean(row.details())))
                    .filter(row -> row.name() != null || row.role() != null || row.phone() != null
                            || row.details() != null)
                    .forEach(claim.getThirdParties()::add);
        }
        claim.setDeclarationAccurate(Boolean.TRUE.equals(form.declarationAccurate()));
        claim.setDeclarationConsent(Boolean.TRUE.equals(form.declarationConsent()));
    }

    /// Writes a history row for a change to a claim.
    ///
    /// @param claim    the claim
    /// @param action   what was done
    /// @param comments the comment, or `null`
    /// @param user     who did it
    private void record(Claim claim, HistoryAction action, String comments, CurrentUser user) {
        ActionHistory history = new ActionHistory();
        history.setClaimId(claim.getId());
        history.setAction(action);
        history.setComments(comments);
        history.setActionedBy(user.username());
        history.setActionedOn(claim.getModifiedOn());
        historyRepository.save(history);
    }

    /// Builds the form view of a claim for the user.
    ///
    /// @param claim the claim
    /// @param user  the signed-in user
    /// @return the claim with the user's rights, its problems and its history
    private ClaimDetail detail(Claim claim, CurrentUser user) {
        boolean owner = isOwner(user, claim);
        boolean editable = owner && EDITABLE.contains(claim.getStatus());
        List<Problem> problems = editable ? ClaimValidator.check(claim, today()) : List.of();
        List<HistoryEntry> history = historyRepository
                .findByClaimIdAndPayoutIdIsNullOrderByActionedOnDescIdDesc(claim.getId())
                .stream().map(HistoryEntry::from).toList();
        return new ClaimDetail(claim.getId(), claim.getRefNo(), claim.getStatus(), claim.getStatus().getLabel(),
                claim.getClaimType(), claim.getPolicyNumber(), claim.getClaimantName(), claim.getClaimantEmail(),
                claim.getClaimantPhone(), claim.getIncidentDate(), claim.getDescription(), claim.getAmountClaimed(),
                claim.getPoliceReportNumber(), List.copyOf(claim.getThirdParties()),
                Set.copyOf(claim.getDocumentsProvided()), claim.isDeclarationAccurate(),
                claim.isDeclarationConsent(), claim.getCreatedBy(), claim.getCreatedOn(), claim.getModifiedOn(),
                claim.getSubmittedOn(), editable, owner && claim.getStatus() == ClaimStatus.DRAFT,
                user.role() == Role.CLAIMS_TEAM && claim.getStatus() == ClaimStatus.UNDER_REVIEW,
                owner && claim.getStatus() == ClaimStatus.COMPLETED, problems, history);
    }

    /// Today's date in Brisbane.
    ///
    /// @return today
    private LocalDate today() {
        return LocalDate.now(clock);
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

    /// Upper-cases text, keeping `null`.
    ///
    /// @param value the text, or `null`
    /// @return the text in capitals, or `null`
    private static String upper(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }
}
