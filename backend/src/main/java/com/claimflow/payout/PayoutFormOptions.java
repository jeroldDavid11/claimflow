package com.claimflow.payout;

import com.claimflow.claim.FormOptions.Option;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/// The choices the payout form offers, so the front end does not keep its own copy of these lists.
///
/// @param payoutTypes the payout types
/// @param documents   the documents and which payout types need them
public record PayoutFormOptions(List<Option> payoutTypes, List<DocumentOption> documents) {

    /// The form's choices (they never change while the app runs).
    public static final PayoutFormOptions INSTANCE = new PayoutFormOptions(
            Arrays.stream(PayoutType.values()).map(type -> new Option(type.name(), type.getLabel())).toList(),
            Arrays.stream(PayoutDocType.values())
                    .map(type -> new DocumentOption(type.name(), type.getLabel(), type.getPayoutTypes()))
                    .toList());

    /// One payout document.
    ///
    /// @param code        the code sent to the back end
    /// @param label       the document as shown
    /// @param payoutTypes the payout types that need it
    public record DocumentOption(String code, String label, Set<PayoutType> payoutTypes) {
    }
}
