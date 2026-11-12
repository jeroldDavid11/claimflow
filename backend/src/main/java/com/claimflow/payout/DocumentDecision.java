package com.claimflow.payout;

import com.claimflow.history.HistoryAction;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The claims team's decision on one payout document.
@Getter
@RequiredArgsConstructor
public enum DocumentDecision {
    // The document is fine
    ACCEPTED("Accepted", HistoryAction.DOCUMENT_ACCEPTED),
    // The document is wrong or unreadable; the agent must replace it
    NOT_ACCEPTED("Not accepted", HistoryAction.DOCUMENT_NOT_ACCEPTED);

    /// The decision as shown to users.
    private final String label;

    /// The history action recorded.
    private final HistoryAction action;
}
