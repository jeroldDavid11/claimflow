package com.claimflow.payout;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lombok.Getter;

/// The documents a payout needs, and which payout types need each one. The claims team accepts or rejects each
/// document separately; uploading the files themselves comes in part 5.
@Getter
public enum PayoutDocType {
    // The invoice or quote being paid
    INVOICE("Invoice or quote", PayoutType.REPAIRER, PayoutType.REIMBURSE_CLAIMANT),
    // A receipt showing the claimant already paid the bill
    PROOF_OF_PAYMENT("Proof of payment (receipt)", PayoutType.REIMBURSE_CLAIMANT),
    // The settlement offer signed by the claimant
    SETTLEMENT_LETTER("Signed settlement acceptance", PayoutType.SETTLEMENT),
    // The payee's bank details on their letterhead or a bank statement
    BANK_DETAILS("Payee bank details", PayoutType.values());

    /// The document as shown to users.
    private final String label;

    /// The payout types that need this document.
    private final Set<PayoutType> payoutTypes;

    /// Creates a document entry.
    ///
    /// @param label       the document as shown to users
    /// @param payoutTypes the payout types that need it
    PayoutDocType(String label, PayoutType... payoutTypes) {
        this.label = label;
        this.payoutTypes = Set.of(payoutTypes);
    }

    /// The documents a payout type needs, in display order.
    ///
    /// @param payoutType the payout type, or `null`
    /// @return the documents, or an empty list when there is no payout type yet
    public static List<PayoutDocType> forType(PayoutType payoutType) {
        if (payoutType == null) {
            return List.of();
        }
        return Arrays.stream(values()).filter(type -> type.payoutTypes.contains(payoutType)).toList();
    }
}
