package com.claimflow.payout;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// What a payout pays for.
@Getter
@RequiredArgsConstructor
public enum PayoutType {
    // Pay a repairer, builder or supplier directly
    REPAIRER("Pay a repairer or supplier"),
    // Pay back the claimant for a bill they have already paid
    REIMBURSE_CLAIMANT("Reimburse the claimant"),
    // Pay the claimant an agreed cash amount instead of repairs
    SETTLEMENT("Cash settlement to the claimant");

    /// The type as shown to users.
    private final String label;
}
