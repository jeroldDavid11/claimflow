package com.claimflow.payout;

import jakarta.validation.constraints.NotNull;

/// The claims team's decision on one payout document.
///
/// @param decision accepted or not accepted
public record DocumentDecisionRequest(@NotNull DocumentDecision decision) {
}
