package com.claimflow.claim;

import com.claimflow.history.HistoryAction;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The claims team's decision on a submitted claim.
@Getter
@RequiredArgsConstructor
public enum Decision {
    // Accept the claim: it is complete
    ACCEPT(ClaimStatus.COMPLETED, HistoryAction.ACCEPTED, false),
    // Send it back to the agent to fix; needs a comment saying what to fix
    REWORK(ClaimStatus.REWORK, HistoryAction.REWORK, true),
    // Stop the claim; needs a comment saying why
    CANCEL(ClaimStatus.CANCELLED, HistoryAction.CANCELLED, true);

    /// The status the claim moves to.
    private final ClaimStatus newStatus;

    /// The history action recorded.
    private final HistoryAction action;

    /// Whether a comment must be given.
    private final boolean commentRequired;
}
