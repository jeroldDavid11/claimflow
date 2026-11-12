package com.claimflow.payout;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/// The claims team's decision on a payout.
///
/// @param decision accept, rework or cancel
/// @param comments why (required for rework and cancel)
public record PayoutDecisionRequest(@NotNull PayoutDecision decision, @Size(max = 1000) String comments) {
}
