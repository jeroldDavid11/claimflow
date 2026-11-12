package com.claimflow.claim;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/// The choices the claim form offers, so the front end does not keep its own copy of these lists.
///
/// @param claimTypes      the claim types
/// @param thirdPartyRoles the third-party roles
/// @param documents       the required documents and which claim types need them
public record FormOptions(List<Option> claimTypes, List<Option> thirdPartyRoles, List<DocumentOption> documents) {

    /// The form's choices (they never change while the app runs).
    public static final FormOptions INSTANCE = new FormOptions(
            Arrays.stream(ClaimType.values()).map(type -> new Option(type.name(), type.getLabel())).toList(),
            Arrays.stream(ThirdPartyRole.values()).map(role -> new Option(role.name(), role.getLabel())).toList(),
            Arrays.stream(RequiredDocument.values())
                    .map(document -> new DocumentOption(document.name(), document.getLabel(), document.getClaimTypes()))
                    .toList());

    /// One choice in a list.
    ///
    /// @param code  the code sent to the back end
    /// @param label the choice as shown
    public record Option(String code, String label) {
    }

    /// One required document.
    ///
    /// @param code       the code sent to the back end
    /// @param label      the document as shown
    /// @param claimTypes the claim types that need it
    public record DocumentOption(String code, String label, Set<ClaimType> claimTypes) {
    }
}
