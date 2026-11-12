package com.claimflow.claim;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The stages a claim moves through.
@Getter
@RequiredArgsConstructor
public enum ClaimStatus {
    // Being filled in by the agent; only the agent sees it
    DRAFT("Draft"),
    // Submitted; the claims team is checking it
    UNDER_REVIEW("Under review"),
    // Sent back to the agent to fix or add documents
    REWORK("Rework"),
    // Accepted by the claims team; payouts can be requested
    COMPLETED("Completed"),
    // Stopped by the agent or the claims team
    CANCELLED("Cancelled"),
    // A draft the agent deleted; never shown in lists
    DRAFT_DELETED("Draft deleted");

    /// The status as shown to users.
    private final String label;
}
