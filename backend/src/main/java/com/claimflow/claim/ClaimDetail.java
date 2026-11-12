package com.claimflow.claim;

import com.claimflow.common.Problem;
import com.claimflow.history.HistoryEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/// A whole claim as the form shows it, with what the signed-in user may do and what still stops it being
/// submitted.
///
/// @param id                  database ID
/// @param refNo               reference number, e.g. `CF-000001`
/// @param status              status code
/// @param statusLabel         status as shown
/// @param claimType           kind of insurance, or `null`
/// @param policyNumber        the policy claimed on
/// @param claimantName        the policy holder
/// @param claimantEmail       the claimant's email address
/// @param claimantPhone       the claimant's phone number
/// @param incidentDate        when the loss happened
/// @param description         what happened
/// @param amountClaimed       amount claimed, in dollars
/// @param policeReportNumber  the police report number
/// @param thirdParties        people involved
/// @param documentsProvided   required documents ticked as received
/// @param declarationAccurate the agent declared the information true and complete
/// @param declarationConsent  the agent declared the claimant agreed
/// @param createdBy           the owner's sign-in name
/// @param createdOn           when the claim was created
/// @param modifiedOn          when the claim last changed
/// @param submittedOn         when it was last submitted, or `null`
/// @param canEdit             the user may save and submit it
/// @param canDelete           the user may delete it (drafts only)
/// @param canDecide           the user may accept, rework or cancel it
/// @param canRequestPayout    the user may request a payout on it (the owner, once completed)
/// @param problems            what still stops it being submitted
/// @param history             its history, newest first
public record ClaimDetail(
        Long id,
        String refNo,
        ClaimStatus status,
        String statusLabel,
        ClaimType claimType,
        String policyNumber,
        String claimantName,
        String claimantEmail,
        String claimantPhone,
        LocalDate incidentDate,
        String description,
        BigDecimal amountClaimed,
        String policeReportNumber,
        List<ThirdParty> thirdParties,
        Set<RequiredDocument> documentsProvided,
        boolean declarationAccurate,
        boolean declarationConsent,
        String createdBy,
        Instant createdOn,
        Instant modifiedOn,
        Instant submittedOn,
        boolean canEdit,
        boolean canDelete,
        boolean canDecide,
        boolean canRequestPayout,
        List<Problem> problems,
        List<HistoryEntry> history) {
}
