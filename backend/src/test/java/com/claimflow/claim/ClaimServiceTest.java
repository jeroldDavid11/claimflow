package com.claimflow.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.claimflow.common.IncompleteException;
import com.claimflow.common.InvalidStateException;
import com.claimflow.common.NotFoundException;
import com.claimflow.config.ClockConfig;
import com.claimflow.email.EmailService;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.history.HistoryAction;
import com.claimflow.security.CurrentUser;
import com.claimflow.security.Role;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

/// Tests for [ClaimService]: which claims each role may see and change, and how the status moves.
@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    /// An agent (owns the test claims).
    private static final CurrentUser AGENT = new CurrentUser("agent1", Role.AGENT);

    /// Another agent.
    private static final CurrentUser OTHER_AGENT = new CurrentUser("agent2", Role.AGENT);

    /// A claims team member.
    private static final CurrentUser CLAIMS_TEAM = new CurrentUser("claims1", Role.CLAIMS_TEAM);

    /// A report reader.
    private static final CurrentUser REPORT_READER = new CurrentUser("reader1", Role.REPORT_READER);

    /// "Now" for every test: 12/11/2026 10:00 in Brisbane.
    private static final Instant NOW = Instant.parse("2026-11-12T00:00:00Z");

    /// The test claim's ID.
    private static final long ID = 17L;

    /// The mocked claim database access.
    @Mock
    private ClaimRepository claimRepository;

    /// The mocked history database access.
    @Mock
    private ActionHistoryRepository historyRepository;

    /// The mocked email sender.
    @Mock
    private EmailService emailService;

    /// The service under test.
    private ClaimService claimService;

    /// Creates the service with the mocks and a fixed clock.
    @BeforeEach
    void setUp() {
        claimService = new ClaimService(claimRepository, historyRepository, emailService,
                Clock.fixed(NOW, ClockConfig.BRISBANE));
    }

    /// My claims: everything of mine except deleted drafts, mapped to list rows.
    @Test
    void listMineLeavesOutDeletedDrafts() {
        when(claimRepository.findByCreatedByAndStatusNotInOrderByModifiedOnDesc(
                "agent1", ClaimService.HIDDEN_FROM_OWNER)).thenReturn(List.of(claim(ClaimStatus.DRAFT)));

        List<ClaimSummary> rows = claimService.list(AGENT, ListScope.MINE, null);

        assertEquals(1, rows.size());
        ClaimSummary row = rows.getFirst();
        assertEquals("CF-000017", row.refNo());
        assertEquals(ClaimStatus.DRAFT, row.status());
        assertEquals("Draft", row.statusLabel());
        assertEquals("Motor", row.claimType());
    }

    /// A new draft with no claim type yet lists with no type label.
    @Test
    void listShowsADraftWithoutAType() {
        Claim draft = claim(ClaimStatus.DRAFT);
        draft.setClaimType(null);
        when(claimRepository.findByCreatedByAndStatusNotInOrderByModifiedOnDesc(
                "agent1", ClaimService.HIDDEN_FROM_OWNER)).thenReturn(List.of(draft));

        assertNull(claimService.list(AGENT, ListScope.MINE, null).getFirst().claimType());
    }

    /// My claims filtered by one status.
    @Test
    void listMineWithAStatus() {
        when(claimRepository.findByCreatedByAndStatusOrderByModifiedOnDesc("agent1", ClaimStatus.REWORK))
                .thenReturn(List.of(claim(ClaimStatus.REWORK)));

        List<ClaimSummary> rows = claimService.list(AGENT, ListScope.MINE, ClaimStatus.REWORK);

        assertEquals("CF-000017", rows.getFirst().refNo());
    }

    /// Asking for deleted drafts gives nothing, without a database call.
    @Test
    void listMineDeletedDraftsIsEmpty() {
        assertTrue(claimService.list(AGENT, ListScope.MINE, ClaimStatus.DRAFT_DELETED).isEmpty());
        verifyNoInteractions(claimRepository);
    }

    /// An agent may not list everyone's claims.
    @Test
    void listAllRefusesAnAgent() {
        assertThrows(AccessDeniedException.class, () -> claimService.list(AGENT, ListScope.ALL, null));
        verifyNoInteractions(claimRepository);
    }

    /// The claims team sees every claim except drafts.
    @Test
    void listAllForTheClaimsTeamLeavesOutDrafts() {
        when(claimRepository.findByStatusNotInOrderByModifiedOnDesc(ClaimService.HIDDEN_FROM_ALL))
                .thenReturn(List.of(claim(ClaimStatus.UNDER_REVIEW)));

        List<ClaimSummary> rows = claimService.list(CLAIMS_TEAM, ListScope.ALL, null);

        assertEquals("CF-000017", rows.getFirst().refNo());
    }

    /// A report reader may list every claim with one status.
    @Test
    void listAllWithAStatusForAReportReader() {
        when(claimRepository.findByStatusOrderByModifiedOnDesc(ClaimStatus.COMPLETED))
                .thenReturn(List.of(claim(ClaimStatus.COMPLETED)));

        List<ClaimSummary> rows = claimService.list(REPORT_READER, ListScope.ALL, ClaimStatus.COMPLETED);

        assertEquals("Completed", rows.getFirst().statusLabel());
    }

    /// Other people's drafts are never listed, even when asked for by status.
    @Test
    void listAllDraftsIsEmpty() {
        assertTrue(claimService.list(CLAIMS_TEAM, ListScope.ALL, ClaimStatus.DRAFT).isEmpty());
        assertTrue(claimService.list(CLAIMS_TEAM, ListScope.ALL, ClaimStatus.DRAFT_DELETED).isEmpty());
        verifyNoInteractions(claimRepository);
    }

    /// The owner sees their draft with full rights and its remaining problems.
    @Test
    void getOwnDraft() {
        stubFind(claim(ClaimStatus.DRAFT));

        ClaimDetail detail = claimService.get(AGENT, ID);

        assertTrue(detail.canEdit());
        assertTrue(detail.canDelete());
        assertFalse(detail.canDecide());
        assertFalse(detail.problems().isEmpty());
    }

    /// Who may see what: drafts only by their owner; deleted drafts by nobody; others' claims not by agents.
    @Test
    void canSeeFollowsTheRoles() {
        assertTrue(ClaimService.canSee(AGENT, claim(ClaimStatus.DRAFT)));
        assertFalse(ClaimService.canSee(AGENT, claim(ClaimStatus.DRAFT_DELETED)));
        assertFalse(ClaimService.canSee(OTHER_AGENT, claim(ClaimStatus.UNDER_REVIEW)));
        assertFalse(ClaimService.canSee(CLAIMS_TEAM, claim(ClaimStatus.DRAFT)));
        assertTrue(ClaimService.canSee(CLAIMS_TEAM, claim(ClaimStatus.REWORK)));
        assertTrue(ClaimService.canSee(REPORT_READER, claim(ClaimStatus.CANCELLED)));
        assertFalse(ClaimService.canSee(REPORT_READER, claim(ClaimStatus.DRAFT_DELETED)));
    }

    /// Another agent's claim is "not found", not "forbidden", so its existence is not given away.
    @Test
    void getOtherAgentsClaimIsNotFound() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        assertThrows(NotFoundException.class, () -> claimService.get(OTHER_AGENT, ID));
    }

    /// A missing claim is not found.
    @Test
    void getMissingClaimIsNotFound() {
        when(claimRepository.findById(ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> claimService.get(CLAIMS_TEAM, ID));
    }

    /// The claims team sees a claim under review with the right to decide but not to edit, and no problems.
    @Test
    void getUnderReviewForTheClaimsTeam() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        ClaimDetail detail = claimService.get(CLAIMS_TEAM, ID);

        assertTrue(detail.canDecide());
        assertFalse(detail.canEdit());
        assertFalse(detail.canDelete());
        assertTrue(detail.problems().isEmpty());
    }

    /// A report reader may look but never decide.
    @Test
    void getUnderReviewForAReportReader() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        assertFalse(claimService.get(REPORT_READER, ID).canDecide());
    }

    /// An agent's new draft is saved, given its reference number from the ID, cleaned up and recorded.
    @Test
    void createStartsADraft() {
        when(claimRepository.saveAndFlush(any(Claim.class))).thenAnswer(invocation -> {
            Claim saved = invocation.getArgument(0);
            saved.setId(ID);
            return saved;
        });
        ClaimForm form = new ClaimForm(ClaimType.HOME, " hom-1 ", "  Jo Bloggs ", "   ", null, null, null, null,
                null, List.of(new ThirdParty(" ", null, "", null),
                        new ThirdParty("Peter", ThirdPartyRole.WITNESS, null, null)), false, false);

        ClaimDetail detail = claimService.create(AGENT, form);

        assertEquals("CF-000017", detail.refNo());
        assertEquals(ClaimStatus.DRAFT, detail.status());
        assertEquals("agent1", detail.createdBy());
        assertEquals("HOM-1", detail.policyNumber());
        assertEquals("Jo Bloggs", detail.claimantName());
        assertNull(detail.claimantEmail());
        assertEquals(List.of(new ThirdParty("Peter", ThirdPartyRole.WITNESS, null, null)), detail.thirdParties());
        assertEquals(NOW, detail.createdOn());
        assertEquals(HistoryAction.CREATED, savedHistory().getAction());
    }

    /// Only agents lodge claims.
    @Test
    void createRefusesOtherRoles() {
        assertThrows(AccessDeniedException.class, () -> claimService.create(CLAIMS_TEAM, emptyForm()));
        assertThrows(AccessDeniedException.class, () -> claimService.create(REPORT_READER, emptyForm()));
        verifyNoInteractions(claimRepository);
    }

    /// Saving replaces the form fields and declarations (not the documents), and records the save.
    @Test
    void saveUpdatesTheClaim() {
        Claim claim = claim(ClaimStatus.REWORK);
        claim.getDocumentsProvided().add(RequiredDocument.PHOTOS);
        stubFind(claim);
        ClaimForm form = new ClaimForm(ClaimType.HEALTH, "HLT-1", "New Name", "new@example.com", "0400 111 222",
                LocalDate.of(2026, 11, 1), "Hospital stay", new BigDecimal("99.95"), null, List.of(), true, true);

        ClaimDetail detail = claimService.save(AGENT, ID, form);

        assertEquals(ClaimType.HEALTH, detail.claimType());
        assertEquals("0400 111 222", detail.claimantPhone());
        // Documents follow the uploads, so saving the form leaves them alone
        assertEquals(Set.of(RequiredDocument.PHOTOS), detail.documentsProvided());
        assertTrue(detail.declarationAccurate());
        assertEquals(NOW, claim.getModifiedOn());
        assertEquals(HistoryAction.SAVED, savedHistory().getAction());
    }

    /// A claim under review cannot be saved.
    @Test
    void saveRefusesAClaimUnderReview() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        assertThrows(InvalidStateException.class, () -> claimService.save(AGENT, ID, emptyForm()));
    }

    /// The claims team may see a rework claim but not change it.
    @Test
    void saveRefusesTheClaimsTeam() {
        stubFind(claim(ClaimStatus.REWORK));

        assertThrows(AccessDeniedException.class, () -> claimService.save(CLAIMS_TEAM, ID, emptyForm()));
    }

    /// Another agent cannot even find the claim.
    @Test
    void saveRefusesAnotherAgent() {
        stubFind(claim(ClaimStatus.DRAFT));

        assertThrows(NotFoundException.class, () -> claimService.save(OTHER_AGENT, ID, emptyForm()));
    }

    /// An incomplete claim is not submitted, nothing changes and no email is sent.
    @Test
    void submitRefusesAnIncompleteClaim() {
        Claim claim = claim(ClaimStatus.DRAFT);
        stubFind(claim);

        IncompleteException exception = assertThrows(IncompleteException.class,
                () -> claimService.submit(AGENT, ID));

        assertFalse(exception.getProblems().isEmpty());
        assertEquals(ClaimStatus.DRAFT, claim.getStatus());
        verifyNoInteractions(emailService);
        verify(historyRepository, never()).save(any());
    }

    /// A complete draft goes under review, is recorded and the claims team is told.
    @Test
    void submitSendsACompleteDraftForReview() {
        Claim claim = complete(ClaimStatus.DRAFT);
        stubFind(claim);

        ClaimDetail detail = claimService.submit(AGENT, ID);

        assertEquals(ClaimStatus.UNDER_REVIEW, detail.status());
        assertEquals(NOW, detail.submittedOn());
        assertFalse(detail.canEdit());
        assertEquals(HistoryAction.SUBMITTED, savedHistory().getAction());
        verify(emailService).send(EmailService.CLAIMS_TEAM, "Claim CF-000017 submitted for review");
    }

    /// A rework claim sent again is recorded as resubmitted.
    @Test
    void submitAfterReworkIsAResubmission() {
        stubFind(complete(ClaimStatus.REWORK));

        claimService.submit(AGENT, ID);

        assertEquals(HistoryAction.RESUBMITTED, savedHistory().getAction());
        verify(emailService).send(EmailService.CLAIMS_TEAM, "Claim CF-000017 resubmitted for review");
    }

    /// A completed claim cannot be submitted again.
    @Test
    void submitRefusesACompletedClaim() {
        stubFind(complete(ClaimStatus.COMPLETED));

        assertThrows(InvalidStateException.class, () -> claimService.submit(AGENT, ID));
    }

    /// Accepting completes the claim, records it and tells the agent; no comment is needed.
    @Test
    void decideAccept() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        ClaimDetail detail = claimService.decide(CLAIMS_TEAM, ID, new DecisionRequest(Decision.ACCEPT, "  "));

        assertEquals(ClaimStatus.COMPLETED, detail.status());
        ActionHistory history = savedHistory();
        assertEquals(HistoryAction.ACCEPTED, history.getAction());
        assertNull(history.getComments());
        assertEquals("claims1", history.getActionedBy());
        verify(emailService).send("agent1", "Claim CF-000017: accepted");
    }

    /// Rework sends the claim back with the comment.
    @Test
    void decideRework() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));

        ClaimDetail detail = claimService.decide(CLAIMS_TEAM, ID,
                new DecisionRequest(Decision.REWORK, " Add photos. "));

        assertEquals(ClaimStatus.REWORK, detail.status());
        assertEquals("Add photos.", savedHistory().getComments());
        verify(emailService).send("agent1", "Claim CF-000017: sent back for rework");
    }

    /// Rework and cancel need a comment.
    @Test
    void decideNeedsACommentForReworkAndCancel() {
        Claim claim = claim(ClaimStatus.UNDER_REVIEW);
        stubFind(claim);

        assertThrows(IncompleteException.class,
                () -> claimService.decide(CLAIMS_TEAM, ID, new DecisionRequest(Decision.REWORK, null)));
        assertThrows(IncompleteException.class,
                () -> claimService.decide(CLAIMS_TEAM, ID, new DecisionRequest(Decision.CANCEL, " ")));
        assertEquals(ClaimStatus.UNDER_REVIEW, claim.getStatus());
        verify(emailService, never()).send(anyString(), anyString());
    }

    /// Only the claims team decides; the owner and report readers may not.
    @Test
    void decideRefusesOtherRoles() {
        stubFind(claim(ClaimStatus.UNDER_REVIEW));
        DecisionRequest accept = new DecisionRequest(Decision.ACCEPT, null);

        assertThrows(AccessDeniedException.class, () -> claimService.decide(AGENT, ID, accept));
        assertThrows(AccessDeniedException.class, () -> claimService.decide(REPORT_READER, ID, accept));
    }

    /// Only claims under review can be decided.
    @Test
    void decideRefusesAClaimNotUnderReview() {
        stubFind(claim(ClaimStatus.COMPLETED));

        assertThrows(InvalidStateException.class,
                () -> claimService.decide(CLAIMS_TEAM, ID, new DecisionRequest(Decision.CANCEL, "Too late")));
    }

    /// Deleting a draft keeps it as a deleted draft and records it.
    @Test
    void deleteADraft() {
        Claim claim = claim(ClaimStatus.DRAFT);
        stubFind(claim);

        claimService.delete(AGENT, ID);

        assertEquals(ClaimStatus.DRAFT_DELETED, claim.getStatus());
        assertEquals(HistoryAction.DRAFT_DELETED, savedHistory().getAction());
    }

    /// Only drafts can be deleted.
    @Test
    void deleteRefusesAReworkClaim() {
        stubFind(claim(ClaimStatus.REWORK));

        assertThrows(InvalidStateException.class, () -> claimService.delete(AGENT, ID));
    }

    /// Text is trimmed and blank text becomes empty.
    @Test
    void cleanTrimsText() {
        assertEquals("a b", ClaimService.clean("  a b "));
        assertNull(ClaimService.clean("   "));
        assertNull(ClaimService.clean(null));
    }

    /// Makes the repository return the claim for [#ID].
    ///
    /// @param claim the claim
    private void stubFind(Claim claim) {
        when(claimRepository.findById(ID)).thenReturn(Optional.of(claim));
    }

    /// The history row the service saved (the test fails unless exactly one was saved).
    ///
    /// @return the history row
    private ActionHistory savedHistory() {
        ArgumentCaptor<ActionHistory> captor = ArgumentCaptor.forClass(ActionHistory.class);
        verify(historyRepository).save(captor.capture());
        return captor.getValue();
    }

    /// An empty claim form.
    ///
    /// @return the form
    private static ClaimForm emptyForm() {
        return new ClaimForm(null, null, null, null, null, null, null, null, null, null, false, false);
    }

    /// Builds agent1's Motor claim `CF-000017` with the given status.
    ///
    /// @param status the status
    /// @return the claim
    private static Claim claim(ClaimStatus status) {
        Claim claim = new Claim();
        claim.setId(ID);
        claim.setRefNo("CF-000017");
        claim.setStatus(status);
        claim.setClaimType(ClaimType.MOTOR);
        claim.setPolicyNumber("MTR-000001");
        claim.setClaimantName("Test Claimant");
        claim.setIncidentDate(LocalDate.of(2026, 10, 1));
        claim.setAmountClaimed(new BigDecimal("100.00"));
        claim.setCreatedBy("agent1");
        claim.setCreatedOn(Instant.parse("2026-10-02T00:00:00Z"));
        claim.setModifiedOn(Instant.parse("2026-10-02T00:00:00Z"));
        return claim;
    }

    /// Builds agent1's claim with everything needed to submit it.
    ///
    /// @param status the status
    /// @return the claim
    private static Claim complete(ClaimStatus status) {
        Claim claim = ClaimValidatorTest.complete(ClaimType.MOTOR);
        claim.setId(ID);
        claim.setRefNo("CF-000017");
        claim.setStatus(status);
        claim.setCreatedBy("agent1");
        return claim;
    }
}
