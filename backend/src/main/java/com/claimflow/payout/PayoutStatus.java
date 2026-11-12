package com.claimflow.payout;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The stages a payout moves through (like a payment request in Deceased Estates).
@Getter
@RequiredArgsConstructor
public enum PayoutStatus {
    // Being filled in by the agent; only the agent sees it
    DRAFT("Draft"),
    // Submitted; the claims team is checking it
    UNDER_REVIEW("Under review"),
    // Sent back to the agent to fix
    REWORK("Rework"),
    // Accepted by the claims team for payment
    ACCEPTED("Accepted"),
    // Stopped by the claims team
    CANCELLED("Cancelled"),
    // A draft the agent deleted; never shown
    DRAFT_DELETED("Draft deleted");

    /// The status as shown to users.
    private final String label;
}
