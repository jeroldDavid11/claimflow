package com.claimflow.claim;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/// The claims team's decision, as sent from step 6.
///
/// @param decision accept, rework or cancel
/// @param comments why (required for rework and cancel)
public record DecisionRequest(@NotNull Decision decision, @Size(max = 1000) String comments) {
}
