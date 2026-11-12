package com.claimflow.report;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// Whether a report row is about a claim or a payout.
@Getter
@RequiredArgsConstructor
public enum RecordKind {
    // A claim
    CLAIM("Claim"),
    // A payout
    PAYOUT("Payout");

    /// The kind as shown to users.
    private final String label;
}
