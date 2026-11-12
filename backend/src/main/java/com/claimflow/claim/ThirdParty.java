package com.claimflow.claim;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.Size;

/// A person involved in the incident (a row of the "Third parties" step).
///
/// Stored as a row of the `claim_third_party` table and also used as-is in the claim form.
///
/// @param name    the person's name
/// @param role    how they were involved
/// @param phone   their phone number
/// @param details anything else (e.g. registration number, insurer, what they saw)
@Embeddable
public record ThirdParty(
        @Size(max = 100) @Column(length = 100) String name,
        @Enumerated(EnumType.STRING) @Column(length = 20) ThirdPartyRole role,
        @Size(max = 30) @Column(length = 30) String phone,
        @Size(max = 500) @Column(length = 500) String details) {
}
