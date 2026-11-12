package com.claimflow.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.claimflow.common.Problem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/// Tests for [ClaimValidator]: what stops a claim being submitted, step by step.
class ClaimValidatorTest {

    /// Today, for the incident-date check.
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 12);

    /// A complete Home claim has no problems.
    @Test
    void completeClaimHasNoProblems() {
        assertTrue(ClaimValidator.check(complete(ClaimType.HOME), TODAY).isEmpty());
    }

    /// A Motor claim needing the police report number and its documents is also complete once they are given.
    @Test
    void completeMotorClaimHasNoProblems() {
        assertTrue(ClaimValidator.check(complete(ClaimType.MOTOR), TODAY).isEmpty());
    }

    /// An empty draft has a problem on every step except third parties.
    @Test
    void emptyDraftHasProblemsOnEachStep() {
        List<Problem> problems = ClaimValidator.check(new Claim(), TODAY);

        assertEquals(List.of("claimType", "policyNumber", "claimantName", "claimantEmail", "incidentDate",
                        "description", "amountClaimed", "documentsProvided", "declarationAccurate",
                        "declarationConsent"),
                problems.stream().map(Problem::field).toList());
        assertEquals(Set.of(1, 2, 4, 5), Set.copyOf(problems.stream().map(Problem::step).toList()));
    }

    /// Spaces only count as missing.
    @Test
    void blankTextIsMissing() {
        Claim claim = complete(ClaimType.HOME);
        claim.setClaimantName("   ");

        assertEquals(List.of(new Problem(1, "claimantName", "Enter the claimant's name.")),
                ClaimValidator.check(claim, TODAY));
    }

    /// An incident tomorrow is refused; today is fine.
    @Test
    void incidentDateCannotBeInTheFuture() {
        Claim claim = complete(ClaimType.HOME);
        claim.setIncidentDate(TODAY.plusDays(1));

        assertEquals("The incident date cannot be in the future.",
                ClaimValidator.check(claim, TODAY).getFirst().message());

        claim.setIncidentDate(TODAY);
        assertTrue(ClaimValidator.check(claim, TODAY).isEmpty());
    }

    /// The amount must be more than zero.
    @Test
    void amountMustBePositive() {
        Claim claim = complete(ClaimType.HOME);
        claim.setAmountClaimed(BigDecimal.ZERO);

        assertEquals("amountClaimed", ClaimValidator.check(claim, TODAY).getFirst().field());
    }

    /// Motor and Contents need a police report number; Home does not.
    @Test
    void policeReportNeededForMotorAndContentsOnly() {
        Claim motor = complete(ClaimType.MOTOR);
        motor.setPoliceReportNumber(null);
        Claim contents = complete(ClaimType.CONTENTS);
        contents.setPoliceReportNumber(null);
        Claim home = complete(ClaimType.HOME);
        home.setPoliceReportNumber(null);

        assertEquals("policeReportNumber", ClaimValidator.check(motor, TODAY).getFirst().field());
        assertEquals("policeReportNumber", ClaimValidator.check(contents, TODAY).getFirst().field());
        assertTrue(ClaimValidator.check(home, TODAY).isEmpty());
    }

    /// Each third-party row needs a name and a role; the problem names the row.
    @Test
    void thirdPartyNeedsNameAndRole() {
        Claim claim = complete(ClaimType.HOME);
        claim.getThirdParties().add(new ThirdParty("Peter Long", ThirdPartyRole.WITNESS, null, null));
        claim.getThirdParties().add(new ThirdParty(null, ThirdPartyRole.WITNESS, "0400 000 000", null));
        claim.getThirdParties().add(new ThirdParty("No Role", null, null, null));

        List<Problem> problems = ClaimValidator.check(claim, TODAY);

        assertEquals(List.of(
                new Problem(3, "thirdParties[1]", "Third party 2 needs a name and a role."),
                new Problem(3, "thirdParties[2]", "Third party 3 needs a name and a role.")), problems);
    }

    /// Each document without a file is its own problem.
    @Test
    void missingDocumentsAreListed() {
        Claim claim = complete(ClaimType.HEALTH);
        claim.getDocumentsProvided().remove(RequiredDocument.MEDICAL_INVOICE);

        assertEquals(List.of(new Problem(4, "documentsProvided.MEDICAL_INVOICE",
                "Upload \"Itemised medical invoice\".")), ClaimValidator.check(claim, TODAY));
    }

    /// Extra documents ticked for another claim type do no harm.
    @Test
    void extraDocumentsAreIgnored() {
        Claim claim = complete(ClaimType.HEALTH);
        claim.getDocumentsProvided().add(RequiredDocument.TRAVEL_BOOKING);

        assertTrue(ClaimValidator.check(claim, TODAY).isEmpty());
    }

    /// Both declarations are needed.
    @Test
    void bothDeclarationsAreNeeded() {
        Claim claim = complete(ClaimType.HOME);
        claim.setDeclarationConsent(false);

        assertEquals(List.of(new Problem(5, "declarationConsent", "Confirm the claimant agreed to this claim.")),
                ClaimValidator.check(claim, TODAY));
    }

    /// Builds a claim of the given type with everything filled in and every required document ticked.
    ///
    /// @param type the claim type
    /// @return the claim
    static Claim complete(ClaimType type) {
        Claim claim = new Claim();
        claim.setClaimType(type);
        claim.setPolicyNumber("POL-000001");
        claim.setClaimantName("Test Claimant");
        claim.setClaimantEmail("test@example.com");
        claim.setIncidentDate(TODAY.minusDays(3));
        claim.setDescription("Something happened.");
        claim.setAmountClaimed(new BigDecimal("250.00"));
        claim.setPoliceReportNumber("QP123");
        claim.getDocumentsProvided().addAll(RequiredDocument.forType(type));
        claim.setDeclarationAccurate(true);
        claim.setDeclarationConsent(true);
        return claim;
    }
}
