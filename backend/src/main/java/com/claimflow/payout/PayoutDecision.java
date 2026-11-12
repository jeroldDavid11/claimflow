package com.claimflow.payout;

import com.claimflow.history.HistoryAction;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The claims team's decision on a submitted payout.
@Getter
@RequiredArgsConstructor
public enum PayoutDecision {
    // Accept the payout for payment; every document must be accepted first
    ACCEPT(PayoutStatus.ACCEPTED, HistoryAction.ACCEPTED, false),
    // Send it back to the agent to fix; needs a comment saying what to fix
    REWORK(PayoutStatus.REWORK, HistoryAction.REWORK, true),
    // Stop the payout; needs a comment saying why
    CANCEL(PayoutStatus.CANCELLED, HistoryAction.CANCELLED, true);

    /// The status the payout moves to.
    private final PayoutStatus newStatus;

    /// The history action recorded.
    private final HistoryAction action;

    /// Whether a comment must be given.
    private final boolean commentRequired;
}
