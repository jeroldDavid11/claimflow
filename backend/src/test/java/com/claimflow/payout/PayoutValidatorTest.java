package com.claimflow.payout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.claimflow.common.Problem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/// Tests for [PayoutValidator]: what stops a payout being submitted, and being accepted.
class PayoutValidatorTest {

    /// Today, for the due-date check.
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 12);

    /// Plenty left on the claim.
    private static final BigDecimal PLENTY = new BigDecimal("5000.00");

    /// A complete payout of each type has no problems.
    @Test
    void completePayoutsHaveNoProblems() {
        for (PayoutType type : PayoutType.values()) {
            assertTrue(PayoutValidator.check(complete(type), TODAY, PLENTY).isEmpty(), type.name());
        }
    }

    /// An empty draft has a problem on each field of step 1, on the documents and on the checklist.
    @Test
    void emptyDraftHasProblemsOnEachStep() {
        List<Problem> problems = PayoutValidator.check(new Payout(), TODAY, PLENTY);

        assertEquals(List.of("payoutType", "payeeName", "amount", "dueDate", "bsb", "accountNumber", "documents",
                "declarationPayeeChecked"), problems.stream().map(Problem::field).toList());
    }

    /// The amount may use up exactly what is left on the claim, but no more.
    @Test
    void amountCannotBeMoreThanWhatIsLeft() {
        Payout payout = complete(PayoutType.REPAIRER);
        payout.setAmount(new BigDecimal("650.00"));
        assertTrue(PayoutValidator.check(payout, TODAY, new BigDecimal("650.00")).isEmpty());

        payout.setAmount(new BigDecimal("650.01"));
        assertEquals(List.of(new Problem(1, "amount", "The amount is more than the $650.00 left on the claim.")),
                PayoutValidator.check(payout, TODAY, new BigDecimal("650.00")));
    }

    /// The amount must be more than zero.
    @Test
    void amountMustBePositive() {
        Payout payout = complete(PayoutType.REPAIRER);
        payout.setAmount(BigDecimal.ZERO);

        assertEquals("Enter the amount (more than $0).", PayoutValidator.check(payout, TODAY, PLENTY).getFirst()
                .message());
    }

    /// A due date of today is fine; yesterday is not.
    @Test
    void dueDateCannotBeInThePast() {
        Payout payout = complete(PayoutType.REPAIRER);
        payout.setDueDate(TODAY);
        assertTrue(PayoutValidator.check(payout, TODAY, PLENTY).isEmpty());

        payout.setDueDate(TODAY.minusDays(1));
        assertEquals("The due date cannot be in the past.",
                PayoutValidator.check(payout, TODAY, PLENTY).getFirst().message());
    }

    /// The BSB must be stored as 123-456 and the account number as 6 to 10 digits.
    @Test
    void bankDetailsMustBeComplete() {
        Payout payout = complete(PayoutType.REPAIRER);
        payout.setBsb("06400");
        payout.setAccountNumber("12345");

        assertEquals(List.of("bsb", "accountNumber"),
                PayoutValidator.check(payout, TODAY, PLENTY).stream().map(Problem::field).toList());
    }

    /// Each document the payout type needs must be ticked.
    @Test
    void missingDocumentsAreListed() {
        Payout payout = complete(PayoutType.REIMBURSE_CLAIMANT);
        payout.getDocuments().removeIf(document -> document.documentType() == PayoutDocType.PROOF_OF_PAYMENT);

        assertEquals(List.of(new Problem(2, "documents.PROOF_OF_PAYMENT",
                "Upload \"Proof of payment (receipt)\".")),
                PayoutValidator.check(payout, TODAY, PLENTY));
    }

    /// A document the claims team did not accept must be replaced; an accepted or undecided one is fine.
    @Test
    void documentNotAcceptedMustBeReplaced() {
        Payout payout = complete(PayoutType.REPAIRER);
        payout.getDocuments().set(0, decided(PayoutDocType.INVOICE, DocumentDecision.ACCEPTED));
        assertTrue(PayoutValidator.check(payout, TODAY, PLENTY).isEmpty());

        payout.getDocuments().set(1, decided(PayoutDocType.BANK_DETAILS, DocumentDecision.NOT_ACCEPTED));
        assertEquals(List.of(new Problem(2, "documents.BANK_DETAILS",
                "Replace \"Payee bank details\": the claims team did not accept it.")),
                PayoutValidator.check(payout, TODAY, PLENTY));
    }

    /// The payee-checked declaration is needed.
    @Test
    void declarationIsNeeded() {
        Payout payout = complete(PayoutType.SETTLEMENT);
        payout.setDeclarationPayeeChecked(false);

        assertEquals("declarationPayeeChecked", PayoutValidator.check(payout, TODAY, PLENTY).getFirst().field());
    }

    /// A payout can be accepted once every document it needs is accepted.
    @Test
    void acceptNeedsEveryDocumentAccepted() {
        Payout payout = complete(PayoutType.REPAIRER);
        assertEquals(List.of("documents.INVOICE", "documents.BANK_DETAILS"),
                PayoutValidator.checkAccept(payout).stream().map(Problem::field).toList());

        payout.getDocuments().replaceAll(document -> decided(document.documentType(), DocumentDecision.ACCEPTED));
        assertTrue(PayoutValidator.checkAccept(payout).isEmpty());

        payout.getDocuments().set(1, decided(PayoutDocType.BANK_DETAILS, DocumentDecision.NOT_ACCEPTED));
        assertEquals(List.of(new Problem(2, "documents.BANK_DETAILS",
                "Accept \"Payee bank details\" before accepting the payout.")), PayoutValidator.checkAccept(payout));
    }

    /// Dollars are shown the Australian way.
    @Test
    void moneyIsInAustralianDollars() {
        assertEquals("$12,780.00", PayoutValidator.money(new BigDecimal("12780")));
    }

    /// Builds a payout of the given type with everything filled in and every document ticked (undecided).
    ///
    /// @param type the payout type
    /// @return the payout
    static Payout complete(PayoutType type) {
        Payout payout = new Payout();
        payout.setPayoutType(type);
        payout.setPayeeName("Test Payee");
        payout.setAmount(new BigDecimal("100.00"));
        payout.setDueDate(TODAY.plusDays(5));
        payout.setBsb("064-000");
        payout.setAccountNumber("12345678");
        PayoutDocType.forType(type).stream().map(PayoutDocument::undecided).forEach(payout.getDocuments()::add);
        payout.setDeclarationPayeeChecked(true);
        return payout;
    }

    /// A document with a decision.
    ///
    /// @param type     the document
    /// @param decision the decision
    /// @return the decided document
    static PayoutDocument decided(PayoutDocType type, DocumentDecision decision) {
        return new PayoutDocument(type, decision, "claims1", Instant.parse("2026-11-12T00:00:00Z"));
    }
}
