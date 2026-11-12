package com.claimflow.claim;

import com.claimflow.common.Problem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// The submit checks: everything a claim needs before the claims team can review it, step by step.
///
/// Drafts may be saved with any of this missing. The checks run on the server when the claim is submitted, and
/// on every load so the form can tick off the complete steps.
public final class ClaimValidator {

    /// Step 1: claimant and policy.
    public static final int STEP_CLAIMANT = 1;

    /// Step 2: incident.
    public static final int STEP_INCIDENT = 2;

    /// Step 3: third parties.
    public static final int STEP_THIRD_PARTIES = 3;

    /// Step 4: documents.
    public static final int STEP_DOCUMENTS = 4;

    /// Step 5: agent checklist.
    public static final int STEP_CHECKLIST = 5;

    /// Step 6: decision and history.
    public static final int STEP_DECISION = 6;

    /// Claim types that need a police report number.
    static final Set<ClaimType> NEEDS_POLICE_REPORT = Set.of(ClaimType.MOTOR, ClaimType.CONTENTS);

    /// Not instantiated: the checks are static.
    private ClaimValidator() {
    }

    /// Checks a claim.
    ///
    /// @param claim the claim
    /// @param today today's date in Brisbane (an incident cannot be in the future)
    /// @return the problems, in step order; empty when the claim can be submitted
    public static List<Problem> check(Claim claim, LocalDate today) {
        List<Problem> problems = new ArrayList<>();
        checkClaimant(claim, problems);
        checkIncident(claim, today, problems);
        checkThirdParties(claim, problems);
        checkDocuments(claim, problems);
        checkChecklist(claim, problems);
        return problems;
    }

    /// Step 1: claim type, policy number, claimant name and email.
    ///
    /// @param claim    the claim
    /// @param problems where to add problems
    private static void checkClaimant(Claim claim, List<Problem> problems) {
        if (claim.getClaimType() == null) {
            problems.add(new Problem(STEP_CLAIMANT, "claimType", "Choose the claim type."));
        }
        require(claim.getPolicyNumber(), STEP_CLAIMANT, "policyNumber", "Enter the policy number.", problems);
        require(claim.getClaimantName(), STEP_CLAIMANT, "claimantName", "Enter the claimant's name.", problems);
        require(claim.getClaimantEmail(), STEP_CLAIMANT, "claimantEmail", "Enter the claimant's email.", problems);
    }

    /// Step 2: incident date, description, amount, and a police report number for Motor and Contents.
    ///
    /// @param claim    the claim
    /// @param today    today's date
    /// @param problems where to add problems
    private static void checkIncident(Claim claim, LocalDate today, List<Problem> problems) {
        if (claim.getIncidentDate() == null) {
            problems.add(new Problem(STEP_INCIDENT, "incidentDate", "Enter the incident date."));
        } else if (claim.getIncidentDate().isAfter(today)) {
            problems.add(new Problem(STEP_INCIDENT, "incidentDate", "The incident date cannot be in the future."));
        }
        require(claim.getDescription(), STEP_INCIDENT, "description", "Describe what happened.", problems);
        BigDecimal amount = claim.getAmountClaimed();
        if (amount == null || amount.signum() <= 0) {
            problems.add(new Problem(STEP_INCIDENT, "amountClaimed", "Enter the amount claimed (more than $0)."));
        }
        // Set.of(...).contains(null) throws, and a draft may have no claim type yet
        if (claim.getClaimType() != null && NEEDS_POLICE_REPORT.contains(claim.getClaimType())) {
            require(claim.getPoliceReportNumber(), STEP_INCIDENT, "policeReportNumber",
                    "Enter the police report number.", problems);
        }
    }

    /// Step 3: third parties are optional, but each row needs a name and a role.
    ///
    /// @param claim    the claim
    /// @param problems where to add problems
    private static void checkThirdParties(Claim claim, List<Problem> problems) {
        List<ThirdParty> thirdParties = claim.getThirdParties();
        for (int i = 0; i < thirdParties.size(); i++) {
            ThirdParty thirdParty = thirdParties.get(i);
            if (isBlank(thirdParty.name()) || thirdParty.role() == null) {
                problems.add(new Problem(STEP_THIRD_PARTIES, "thirdParties[" + i + "]",
                        "Third party " + (i + 1) + " needs a name and a role."));
            }
        }
    }

    /// Step 4: every document the claim type needs has at least one uploaded file.
    ///
    /// @param claim    the claim
    /// @param problems where to add problems
    private static void checkDocuments(Claim claim, List<Problem> problems) {
        if (claim.getClaimType() == null) {
            problems.add(new Problem(STEP_DOCUMENTS, "documentsProvided",
                    "Choose the claim type first to see the documents it needs."));
            return;
        }
        for (RequiredDocument document : RequiredDocument.forType(claim.getClaimType())) {
            if (!claim.getDocumentsProvided().contains(document)) {
                problems.add(new Problem(STEP_DOCUMENTS, "documentsProvided." + document.name(),
                        "Upload \"" + document.getLabel() + "\"."));
            }
        }
    }

    /// Step 5: both declarations are ticked.
    ///
    /// @param claim    the claim
    /// @param problems where to add problems
    private static void checkChecklist(Claim claim, List<Problem> problems) {
        if (!claim.isDeclarationAccurate()) {
            problems.add(new Problem(STEP_CHECKLIST, "declarationAccurate",
                    "Confirm the information is true and complete."));
        }
        if (!claim.isDeclarationConsent()) {
            problems.add(new Problem(STEP_CHECKLIST, "declarationConsent",
                    "Confirm the claimant agreed to this claim."));
        }
    }

    /// Adds a problem when a text value is missing.
    ///
    /// @param value    the value
    /// @param step     the step it belongs to
    /// @param field    the field name
    /// @param message  the message when it is missing
    /// @param problems where to add the problem
    private static void require(String value, int step, String field, String message, List<Problem> problems) {
        if (isBlank(value)) {
            problems.add(new Problem(step, field, message));
        }
    }

    /// Whether a text value is missing.
    ///
    /// @param value the value
    /// @return `true` when it is `null` or only spaces
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
