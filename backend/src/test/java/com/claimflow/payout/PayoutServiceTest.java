package com.claimflow.payout;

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

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.claim.ListScope;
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

/// Tests for [PayoutService]: who may see and change payouts, document decisions, and how the status moves.
@ExtendWith(MockitoExtension.class)
class PayoutServiceTest {

    /// The claim's owner.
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
    private static final long CLAIM_ID = 1L;

    /// The test payout's ID.
    private static final long ID = 7L;

    /// The mocked payout database access.
    @Mock
    private PayoutRepository payoutRepository;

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
    private PayoutService payoutService;

    /// Creates the service with the mocks and a fixed clock.
    @BeforeEach
    void setUp() {
        payoutService = new PayoutService(payoutRepository, claimRepository, historyRepository, emailService,
                Clock.fixed(NOW, ClockConfig.BRISBANE));
    }

    /// The owner starts a draft payout on a completed claim; it gets its reference number and a history row.
    @Test
    void createStartsADraft() {
        stubClaim(claim(ClaimStatus.COMPLETED));
        when(payoutRepository.saveAndFlush(any(Payout.class))).thenAnswer(invocation -> {
            Payout saved = invocation.getArgument(0);
            saved.setId(ID);
            return saved;
        });

        PayoutDetail detail = payoutService.create(AGENT, CLAIM_ID, form(" 064000 "));

        assertEquals("PO-000007", detail.refNo());
        assertEquals(PayoutStatus.DRAFT, detail.status());
        assertEquals("CF-000001", detail.claimRefNo());
        assertEquals("064-000", detail.bsb());
        assertEquals(new BigDecimal("4850.00"), detail.remaining());
        assertTrue(detail.documents().isEmpty());
        assertTrue(detail.canEdit());
        ActionHistory history = savedHistory();
        assertEquals(HistoryAction.CREATED, history.getAction());
        assertEquals(ID, history.getPayoutId());
        assertEquals(CLAIM_ID, history.getClaimId());
    }

    /// Payouts are only requested on completed claims.
    @Test
    void createRefusesAClaimNotCompleted() {
        stubClaim(claim(ClaimStatus.UNDER_REVIEW));

        assertThrows(InvalidStateException.class, () -> payoutService.create(AGENT, CLAIM_ID, emptyForm()));
    }

    /// The claims team can see the claim but may not request payouts on it.
    @Test
    void createRefusesTheClaimsTeam() {
        stubClaim(claim(ClaimStatus.COMPLETED));

        assertThrows(AccessDeniedException.class, () -> payoutService.create(CLAIMS_TEAM, CLAIM_ID, emptyForm()));
    }

    /// Another agent cannot even find the claim.
    @Test
    void createRefusesAnotherAgent() {
        stubClaim(claim(ClaimStatus.COMPLETED));

        assertThrows(NotFoundException.class, () -> payoutService.create(OTHER_AGENT, CLAIM_ID, emptyForm()));
    }

    /// Saving changes the form fields but leaves the documents and their decisions alone (they follow uploads).
    @Test
    void saveLeavesDocumentsAlone() {
        Payout payout = payout(PayoutStatus.REWORK);
        payout.getDocuments().set(0, PayoutValidatorTest.decided(PayoutDocType.INVOICE, DocumentDecision.ACCEPTED));
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        PayoutDetail detail = payoutService.save(AGENT, ID, form("064-000"));

        assertEquals("Smash Repairs", detail.payeeName());
        assertEquals("INV-1", detail.reference());
        assertEquals(List.of(PayoutDocType.INVOICE, PayoutDocType.BANK_DETAILS),
                detail.documents().stream().map(PayoutDetail.DocumentView::documentType).toList());
        assertEquals(DocumentDecision.ACCEPTED, detail.documents().getFirst().decision());
        assertEquals(HistoryAction.SAVED, savedHistory().getAction());
    }

    /// A payout under review cannot be saved.
    @Test
    void saveRefusesAPayoutUnderReview() {
        stubPayout(payout(PayoutStatus.UNDER_REVIEW));

        assertThrows(InvalidStateException.class, () -> payoutService.save(AGENT, ID, emptyForm()));
    }

    /// An incomplete payout is not submitted and nobody is emailed.
    @Test
    void submitRefusesAnIncompletePayout() {
        Payout payout = payout(PayoutStatus.DRAFT);
        payout.setPayeeName(null);
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        assertThrows(IncompleteException.class, () -> payoutService.submit(AGENT, ID));
        assertEquals(PayoutStatus.DRAFT, payout.getStatus());
        verifyNoInteractions(emailService);
    }

    /// A complete payout goes under review and the claims team is told.
    @Test
    void submitSendsACompletePayoutForReview() {
        stubFind(payout(PayoutStatus.DRAFT), claim(ClaimStatus.COMPLETED));

        PayoutDetail detail = payoutService.submit(AGENT, ID);

        assertEquals(PayoutStatus.UNDER_REVIEW, detail.status());
        assertEquals(NOW, detail.submittedOn());
        assertEquals(HistoryAction.SUBMITTED, savedHistory().getAction());
        verify(emailService).send(EmailService.CLAIMS_TEAM, "Payout PO-000007 (claim CF-000001) submitted for review");
    }

    /// The claim's other submitted payouts count against what is left; this payout is not counted twice.
    @Test
    void submitRefusesAnAmountOverWhatIsLeft() {
        Payout payout = payout(PayoutStatus.DRAFT);
        payout.setAmount(new BigDecimal("700.00"));
        stubFind(payout, claim(ClaimStatus.COMPLETED));
        Payout other = payout(PayoutStatus.ACCEPTED);
        other.setId(8L);
        other.setAmount(new BigDecimal("4200.00"));
        when(payoutRepository.findByClaimIdAndStatusIn(CLAIM_ID, PayoutService.COMMITTED))
                .thenReturn(List.of(other, payout));

        IncompleteException exception = assertThrows(IncompleteException.class,
                () -> payoutService.submit(AGENT, ID));

        assertEquals("The amount is more than the $650.00 left on the claim.",
                exception.getProblems().getFirst().message());
    }

    /// A document still "not accepted" must be replaced before the payout goes back for review.
    @Test
    void resubmitRefusesADocumentNotAccepted() {
        Payout payout = payout(PayoutStatus.REWORK);
        payout.getDocuments().set(1, PayoutValidatorTest.decided(PayoutDocType.BANK_DETAILS,
                DocumentDecision.NOT_ACCEPTED));
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        IncompleteException exception = assertThrows(IncompleteException.class,
                () -> payoutService.submit(AGENT, ID));

        assertEquals("Replace \"Payee bank details\": the claims team did not accept it.",
                exception.getProblems().getFirst().message());
        assertEquals(PayoutStatus.REWORK, payout.getStatus());
    }

    /// Once the rejected document has been replaced (it is undecided again), the payout is resubmitted.
    @Test
    void resubmitAfterReplacingTheDocument() {
        Payout payout = payout(PayoutStatus.REWORK);
        payout.getDocuments().set(0, PayoutValidatorTest.decided(PayoutDocType.INVOICE, DocumentDecision.ACCEPTED));
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        PayoutDetail detail = payoutService.submit(AGENT, ID);

        assertEquals(PayoutStatus.UNDER_REVIEW, detail.status());
        assertEquals(DocumentDecision.ACCEPTED, detail.documents().getFirst().decision());
        assertEquals(HistoryAction.RESUBMITTED, savedHistory().getAction());
    }

    /// The claims team accepts a document; the history names it.
    @Test
    void decideDocumentRecordsTheDecision() {
        stubFind(payout(PayoutStatus.UNDER_REVIEW), claim(ClaimStatus.COMPLETED));

        PayoutDetail detail = payoutService.decideDocument(CLAIMS_TEAM, ID, PayoutDocType.BANK_DETAILS,
                DocumentDecision.NOT_ACCEPTED);

        PayoutDetail.DocumentView document = detail.documents().get(1);
        assertEquals(DocumentDecision.NOT_ACCEPTED, document.decision());
        assertEquals("claims1", document.decidedBy());
        assertEquals(NOW, document.decidedOn());
        ActionHistory history = savedHistory();
        assertEquals(HistoryAction.DOCUMENT_NOT_ACCEPTED, history.getAction());
        assertEquals("Payee bank details", history.getComments());
    }

    /// A document the payout does not have cannot be decided.
    @Test
    void decideDocumentRefusesAMissingDocument() {
        stubPayout(payout(PayoutStatus.UNDER_REVIEW));

        assertThrows(NotFoundException.class, () -> payoutService.decideDocument(CLAIMS_TEAM, ID,
                PayoutDocType.SETTLEMENT_LETTER, DocumentDecision.ACCEPTED));
    }

    /// Only the claims team decides on documents, and only while the payout is under review.
    @Test
    void decideDocumentRefusesOthersAndOtherStatuses() {
        stubPayout(payout(PayoutStatus.UNDER_REVIEW));
        assertThrows(AccessDeniedException.class, () -> payoutService.decideDocument(REPORT_READER, ID,
                PayoutDocType.INVOICE, DocumentDecision.ACCEPTED));
        assertThrows(AccessDeniedException.class, () -> payoutService.decideDocument(AGENT, ID,
                PayoutDocType.INVOICE, DocumentDecision.ACCEPTED));
    }

    /// Document decisions are refused once the payout is decided.
    @Test
    void decideDocumentRefusesAnAcceptedPayout() {
        stubPayout(payout(PayoutStatus.ACCEPTED));

        assertThrows(InvalidStateException.class, () -> payoutService.decideDocument(CLAIMS_TEAM, ID,
                PayoutDocType.INVOICE, DocumentDecision.NOT_ACCEPTED));
    }

    /// A payout with an undecided document cannot be accepted.
    @Test
    void acceptRefusesUndecidedDocuments() {
        Payout payout = payout(PayoutStatus.UNDER_REVIEW);
        stubPayout(payout);

        assertThrows(IncompleteException.class,
                () -> payoutService.decide(CLAIMS_TEAM, ID, new PayoutDecisionRequest(PayoutDecision.ACCEPT, null)));
        assertEquals(PayoutStatus.UNDER_REVIEW, payout.getStatus());
        verify(emailService, never()).send(anyString(), anyString());
    }

    /// With every document accepted, the payout is accepted and the agent told.
    @Test
    void acceptWithEveryDocumentAccepted() {
        Payout payout = payout(PayoutStatus.UNDER_REVIEW);
        payout.getDocuments().replaceAll(document ->
                PayoutValidatorTest.decided(document.documentType(), DocumentDecision.ACCEPTED));
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        PayoutDetail detail = payoutService.decide(CLAIMS_TEAM, ID,
                new PayoutDecisionRequest(PayoutDecision.ACCEPT, null));

        assertEquals(PayoutStatus.ACCEPTED, detail.status());
        assertFalse(detail.canDecide());
        assertEquals(HistoryAction.ACCEPTED, savedHistory().getAction());
        verify(emailService).send("agent1", "Payout PO-000007: accepted");
    }

    /// Rework needs a comment, and adds to the rework count.
    @Test
    void reworkNeedsACommentAndCounts() {
        Payout payout = payout(PayoutStatus.UNDER_REVIEW);
        stubFind(payout, claim(ClaimStatus.COMPLETED));

        assertThrows(IncompleteException.class,
                () -> payoutService.decide(CLAIMS_TEAM, ID, new PayoutDecisionRequest(PayoutDecision.REWORK, " ")));

        PayoutDetail detail = payoutService.decide(CLAIMS_TEAM, ID,
                new PayoutDecisionRequest(PayoutDecision.REWORK, "Bank details missing."));

        assertEquals(PayoutStatus.REWORK, detail.status());
        assertEquals(1, detail.reworkCount());
        assertEquals("Bank details missing.", savedHistory().getComments());
    }

    /// The owner deletes a draft; anything else cannot be deleted.
    @Test
    void deleteOnlyDrafts() {
        Payout draft = payout(PayoutStatus.DRAFT);
        stubPayout(draft);

        payoutService.delete(AGENT, ID);

        assertEquals(PayoutStatus.DRAFT_DELETED, draft.getStatus());
        assertEquals(HistoryAction.DRAFT_DELETED, savedHistory().getAction());
    }

    /// A payout under review cannot be deleted.
    @Test
    void deleteRefusesAPayoutUnderReview() {
        stubPayout(payout(PayoutStatus.UNDER_REVIEW));

        assertThrows(InvalidStateException.class, () -> payoutService.delete(AGENT, ID));
    }

    /// Who may see what: drafts only by their owner; deleted drafts by nobody.
    @Test
    void canSeeFollowsTheRoles() {
        assertTrue(PayoutService.canSee(AGENT, payout(PayoutStatus.DRAFT)));
        assertFalse(PayoutService.canSee(AGENT, payout(PayoutStatus.DRAFT_DELETED)));
        assertFalse(PayoutService.canSee(OTHER_AGENT, payout(PayoutStatus.ACCEPTED)));
        assertFalse(PayoutService.canSee(CLAIMS_TEAM, payout(PayoutStatus.DRAFT)));
        assertTrue(PayoutService.canSee(CLAIMS_TEAM, payout(PayoutStatus.REWORK)));
        assertTrue(PayoutService.canSee(REPORT_READER, payout(PayoutStatus.CANCELLED)));
    }

    /// The claims team sees a claim's submitted payouts but not its drafts.
    @Test
    void listForClaimLeavesOutDraftsForOthers() {
        stubClaim(claim(ClaimStatus.COMPLETED));
        Payout draft = payout(PayoutStatus.DRAFT);
        Payout submitted = payout(PayoutStatus.UNDER_REVIEW);
        submitted.setRefNo("PO-000008");
        when(payoutRepository.findByClaimIdOrderByCreatedOnDesc(CLAIM_ID)).thenReturn(List.of(draft, submitted));

        assertEquals(List.of("PO-000008"),
                payoutService.listForClaim(CLAIMS_TEAM, CLAIM_ID).stream().map(PayoutSummary::refNo).toList());
        assertEquals(2, payoutService.listForClaim(AGENT, CLAIM_ID).size());
    }

    /// An agent may not list everyone's payouts.
    @Test
    void listAllRefusesAnAgent() {
        assertThrows(AccessDeniedException.class, () -> payoutService.list(AGENT, ListScope.ALL, null));
        verifyNoInteractions(payoutRepository);
    }

    /// Other people's drafts are never listed, even when asked for by status.
    @Test
    void listAllDraftsIsEmpty() {
        assertTrue(payoutService.list(CLAIMS_TEAM, ListScope.ALL, PayoutStatus.DRAFT).isEmpty());
        verifyNoInteractions(payoutRepository);
    }

    /// The list rows carry their claim's reference number and claimant.
    @Test
    void listMineShowsTheClaim() {
        when(payoutRepository.findByCreatedByAndStatusNotInOrderByModifiedOnDesc("agent1",
                PayoutService.HIDDEN_FROM_OWNER)).thenReturn(List.of(payout(PayoutStatus.DRAFT)));
        when(claimRepository.findAllById(Set.of(CLAIM_ID))).thenReturn(List.of(claim(ClaimStatus.COMPLETED)));

        PayoutSummary row = payoutService.list(AGENT, ListScope.MINE, null).getFirst();

        assertEquals("CF-000001", row.claimRefNo());
        assertEquals("Olivia Turner", row.claimantName());
        assertEquals("Pay a repairer or supplier", row.payoutType());
    }

    /// BSBs are stored with their dash; anything else is kept for the submit check to report.
    @Test
    void normaliseBsb() {
        assertEquals("064-000", PayoutService.normaliseBsb("064000"));
        assertEquals("064-000", PayoutService.normaliseBsb(" 064-000 "));
        assertEquals("0640", PayoutService.normaliseBsb("0640"));
        assertNull(PayoutService.normaliseBsb("  "));
    }

    /// Makes the repositories return the payout and its claim.
    ///
    /// @param payout the payout
    /// @param claim  the claim
    private void stubFind(Payout payout, Claim claim) {
        stubPayout(payout);
        stubClaim(claim);
    }

    /// Makes the repository return the payout for [#ID].
    ///
    /// @param payout the payout
    private void stubPayout(Payout payout) {
        when(payoutRepository.findById(ID)).thenReturn(Optional.of(payout));
    }

    /// Makes the repository return the claim for [#CLAIM_ID].
    ///
    /// @param claim the claim
    private void stubClaim(Claim claim) {
        when(claimRepository.findById(CLAIM_ID)).thenReturn(Optional.of(claim));
    }

    /// The history row the service saved (the test fails unless exactly one was saved).
    ///
    /// @return the history row
    private ActionHistory savedHistory() {
        ArgumentCaptor<ActionHistory> captor = ArgumentCaptor.forClass(ActionHistory.class);
        verify(historyRepository).save(captor.capture());
        return captor.getValue();
    }

    /// An empty payout form.
    ///
    /// @return the form
    private static PayoutForm emptyForm() {
        return new PayoutForm(null, null, null, null, null, null, null, null);
    }

    /// A filled-in repairer payout form.
    ///
    /// @param bsb the BSB as typed
    /// @return the form
    private static PayoutForm form(String bsb) {
        return new PayoutForm(PayoutType.REPAIRER, " Smash Repairs ", "inv-1", new BigDecimal("100.00"),
                LocalDate.of(2026, 12, 1), bsb, "12345678", true);
    }

    /// Builds agent1's completed-or-other claim `CF-000001` for $4,850.
    ///
    /// @param status the claim's status
    /// @return the claim
    private static Claim claim(ClaimStatus status) {
        Claim claim = new Claim();
        claim.setId(CLAIM_ID);
        claim.setRefNo("CF-000001");
        claim.setStatus(status);
        claim.setClaimantName("Olivia Turner");
        claim.setAmountClaimed(new BigDecimal("4850.00"));
        claim.setCreatedBy("agent1");
        return claim;
    }

    /// Builds agent1's complete repairer payout `PO-000007` with the given status.
    ///
    /// @param status the status
    /// @return the payout
    private static Payout payout(PayoutStatus status) {
        Payout payout = PayoutValidatorTest.complete(PayoutType.REPAIRER);
        payout.setId(ID);
        payout.setRefNo("PO-000007");
        payout.setClaimId(CLAIM_ID);
        payout.setStatus(status);
        payout.setCreatedBy("agent1");
        payout.setCreatedOn(NOW);
        payout.setModifiedOn(NOW);
        return payout;
    }
}
