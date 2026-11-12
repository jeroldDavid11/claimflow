package com.claimflow.claim;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lombok.Getter;

/// The documents a claim needs before it can be submitted, and which claim types need each one.
///
/// In this part the agent only ticks them off; uploading the files comes in part 5.
@Getter
public enum RequiredDocument {
    // The claim form signed by the claimant
    CLAIM_FORM("Signed claim form", ClaimType.values()),
    // A police report or event number
    POLICE_REPORT("Police report", ClaimType.MOTOR, ClaimType.CONTENTS),
    // Photos of the damage or loss
    PHOTOS("Photos of the damage", ClaimType.MOTOR, ClaimType.HOME, ClaimType.CONTENTS),
    // A quote from a repairer or builder
    REPAIR_QUOTE("Repair quote", ClaimType.MOTOR, ClaimType.HOME),
    // Receipts or other proof the claimant owned the items
    PROOF_OF_OWNERSHIP("Proof of ownership or receipts", ClaimType.CONTENTS, ClaimType.TRAVEL),
    // Bookings and itinerary for the trip
    TRAVEL_BOOKING("Travel booking and itinerary", ClaimType.TRAVEL),
    // An itemised invoice from the hospital or doctor
    MEDICAL_INVOICE("Itemised medical invoice", ClaimType.TRAVEL, ClaimType.HEALTH);

    /// The document as shown to users.
    private final String label;

    /// The claim types that need this document.
    private final Set<ClaimType> claimTypes;

    /// Creates a document entry.
    ///
    /// @param label      the document as shown to users
    /// @param claimTypes the claim types that need it
    RequiredDocument(String label, ClaimType... claimTypes) {
        this.label = label;
        this.claimTypes = Set.of(claimTypes);
    }

    /// The documents a claim type needs, in display order.
    ///
    /// @param claimType the claim type, or `null`
    /// @return the documents, or an empty list when there is no claim type yet
    public static List<RequiredDocument> forType(ClaimType claimType) {
        if (claimType == null) {
            return List.of();
        }
        return Arrays.stream(values()).filter(document -> document.claimTypes.contains(claimType)).toList();
    }
}
