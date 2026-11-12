package com.claimflow.payout;

import com.claimflow.claim.Claim;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/// One row of a payouts list.
///
/// @param id           database ID
/// @param refNo        reference number, e.g. `PO-000001`
/// @param claimId      the claim's database ID
/// @param claimRefNo   the claim's reference number
/// @param claimantName the claimant on the claim
/// @param status       status code
/// @param statusLabel  status as shown
/// @param payoutType   payout type as shown, or `null` on a new draft
/// @param payeeName    who is paid
/// @param amount       the amount, in dollars
/// @param dueDate      when the payment is due
/// @param createdBy    the owner's sign-in name
/// @param modifiedOn   when it last changed
public record PayoutSummary(
        Long id,
        String refNo,
        Long claimId,
        String claimRefNo,
        String claimantName,
        PayoutStatus status,
        String statusLabel,
        String payoutType,
        String payeeName,
        BigDecimal amount,
        LocalDate dueDate,
        String createdBy,
        Instant modifiedOn) {

    /// Builds the list row for a payout.
    ///
    /// @param payout the payout
    /// @param claim  its claim
    /// @return the list row
    public static PayoutSummary from(Payout payout, Claim claim) {
        String typeLabel = payout.getPayoutType() == null ? null : payout.getPayoutType().getLabel();
        return new PayoutSummary(payout.getId(), payout.getRefNo(), claim.getId(), claim.getRefNo(),
                claim.getClaimantName(), payout.getStatus(), payout.getStatus().getLabel(), typeLabel,
                payout.getPayeeName(), payout.getAmount(), payout.getDueDate(), payout.getCreatedBy(),
                payout.getModifiedOn());
    }
}
