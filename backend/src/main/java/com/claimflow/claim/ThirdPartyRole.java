package com.claimflow.claim;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// How a third party was involved in the incident.
@Getter
@RequiredArgsConstructor
public enum ThirdPartyRole {
    // Saw what happened
    WITNESS("Witness"),
    // Drove another vehicle involved
    OTHER_DRIVER("Other driver"),
    // Anyone else involved, e.g. a neighbour or the owner of other property
    OTHER_PARTY("Other party");

    /// The role as shown to users.
    private final String label;
}
