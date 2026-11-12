package com.claimflow.payout;

import com.claimflow.common.Problem;
import com.claimflow.history.HistoryEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/// A whole payout as the form shows it, with its claim, what the user may do, what still stops it being submitted,
/// and its history.
///
/// @param id                      database ID
/// @param refNo                   reference number, e.g. `PO-000001`
/// @param claimId                 the claim's database ID
/// @param claimRefNo              the claim's reference number
/// @param claimantName            the claimant
/// @param amountClaimed           the claim's amount claimed
/// @param remaining               what is left on the claim after its other active payouts
/// @param status                  status code
/// @param statusLabel             status as shown
/// @param payoutType              what it pays for, or `null`
/// @param payeeName               who is paid
/// @param reference               the invoice, quote or settlement reference
/// @param amount                  the amount, in dollars
/// @param dueDate                 when the payment is due
/// @param bsb                     the payee's BSB
/// @param accountNumber           the payee's account number
/// @param declarationPayeeChecked the agent declared the payee details checked
/// @param documents               the documents provided, with the claims team's decisions
/// @param reworkCount             how many times it was sent back
/// @param createdBy               the owner's sign-in name
/// @param createdOn               when it was created
/// @param modifiedOn              when it last changed
/// @param submittedOn             when it was last submitted, or `null`
/// @param canEdit                 the user may save and submit it
/// @param canDelete               the user may delete it (drafts only)
/// @param canDecide               the user may decide on it and its documents
/// @param problems                what still stops it being submitted
/// @param history                 its history, newest first
public record PayoutDetail(
        Long id,
        String refNo,
        Long claimId,
        String claimRefNo,
        String claimantName,
        BigDecimal amountClaimed,
        BigDecimal remaining,
        PayoutStatus status,
        String statusLabel,
        PayoutType payoutType,
        String payeeName,
        String reference,
        BigDecimal amount,
        LocalDate dueDate,
        String bsb,
        String accountNumber,
        boolean declarationPayeeChecked,
        List<DocumentView> documents,
        int reworkCount,
        String createdBy,
        Instant createdOn,
        Instant modifiedOn,
        Instant submittedOn,
        boolean canEdit,
        boolean canDelete,
        boolean canDecide,
        List<Problem> problems,
        List<HistoryEntry> history) {

    /// One document as shown.
    ///
    /// @param documentType  the document code
    /// @param label         the document as shown
    /// @param decision      the decision code, or `null`
    /// @param decisionLabel the decision as shown, or `null`
    /// @param decidedBy     who decided, or `null`
    /// @param decidedOn     when, or `null`
    public record DocumentView(
            PayoutDocType documentType,
            String label,
            DocumentDecision decision,
            String decisionLabel,
            String decidedBy,
            Instant decidedOn) {

        /// Builds the view of a document.
        ///
        /// @param document the document
        /// @return the view
        public static DocumentView from(PayoutDocument document) {
            DocumentDecision decision = document.decision();
            return new DocumentView(document.documentType(), document.documentType().getLabel(), decision,
                    decision == null ? null : decision.getLabel(), document.decidedBy(), document.decidedOn());
        }
    }
}
