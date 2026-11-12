package com.claimflow.payout;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/// One document of a payout, with the claims team's decision on it (a row of the `payout_document` table).
///
/// @param documentType the kind of document
/// @param decision     the claims team's decision, or `null` while undecided
/// @param decidedBy    sign-in name of who decided, or `null`
/// @param decidedOn    when it was decided, or `null`
@Embeddable
public record PayoutDocument(
        @Enumerated(EnumType.STRING) @Column(length = 30, nullable = false) PayoutDocType documentType,
        @Enumerated(EnumType.STRING) @Column(length = 20) DocumentDecision decision,
        @Column(length = 50) String decidedBy,
        Instant decidedOn) {

    /// A document the agent has just ticked, with no decision yet.
    ///
    /// @param documentType the kind of document
    /// @return the undecided document
    public static PayoutDocument undecided(PayoutDocType documentType) {
        return new PayoutDocument(documentType, null, null, null);
    }
}
