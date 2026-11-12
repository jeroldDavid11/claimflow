package com.claimflow.claim;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The kinds of insurance a claim can be made on.
@Getter
@RequiredArgsConstructor
public enum ClaimType {
    // Car accident, theft or damage
    MOTOR("Motor"),
    // Damage to the building
    HOME("Home"),
    // Loss of or damage to belongings
    CONTENTS("Contents"),
    // Cancelled trips, lost luggage, medical costs overseas
    TRAVEL("Travel"),
    // Hospital and extras
    HEALTH("Health");

    /// The type as shown to users.
    private final String label;
}
