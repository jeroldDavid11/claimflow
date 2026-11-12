package com.claimflow.claim;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/// One row of the claims list.
///
/// @param id            database ID
/// @param refNo         reference number, e.g. `CF-000001`
/// @param status        status code, e.g. `UNDER_REVIEW`
/// @param statusLabel   status as shown, e.g. "Under review"
/// @param claimType     claim type as shown, e.g. "Motor", or `null` on a new draft
/// @param policyNumber  the policy claimed on
/// @param claimantName  the policy holder
/// @param incidentDate  when the loss happened
/// @param amountClaimed amount claimed, in dollars
/// @param createdBy     the owner's sign-in name
/// @param modifiedOn    when the claim last changed
public record ClaimSummary(
        Long id,
        String refNo,
        ClaimStatus status,
        String statusLabel,
        String claimType,
        String policyNumber,
        String claimantName,
        LocalDate incidentDate,
        BigDecimal amountClaimed,
        String createdBy,
        Instant modifiedOn) {

    /// Builds the list row for a claim.
    ///
    /// @param claim the claim
    /// @return the list row
    public static ClaimSummary from(Claim claim) {
        String typeLabel = claim.getClaimType() == null ? null : claim.getClaimType().getLabel();
        return new ClaimSummary(claim.getId(), claim.getRefNo(), claim.getStatus(), claim.getStatus().getLabel(),
                typeLabel, claim.getPolicyNumber(), claim.getClaimantName(), claim.getIncidentDate(),
                claim.getAmountClaimed(), claim.getCreatedBy(), claim.getModifiedOn());
    }
}
