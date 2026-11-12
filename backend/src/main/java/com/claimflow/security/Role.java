package com.claimflow.security;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The roles of ClaimFlow users.
@Getter
@RequiredArgsConstructor
public enum Role {
    // An agent lodges claims and sees only their own
    AGENT("Agent", false),
    // The claims team reviews, decides and pays every submitted claim
    CLAIMS_TEAM("Claims team", true),
    // A report reader sees every submitted claim and runs reports, but changes nothing
    REPORT_READER("Report reader", true);

    /// The role's name as shown to users.
    private final String label;

    /// Whether the role sees every submitted claim, not only its own.
    private final boolean seesAllClaims;
}
