package com.claimflow.payout;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/// The payout form as the agent saves it (steps 1 and 3). Every field may be empty on a draft.
///
/// Documents (step 2) are not part of the form: a document is provided once a file is uploaded for it.
///
/// The constraints here are hard limits checked on every save; whether the payout is complete enough to submit
/// is checked by [PayoutValidator].
///
/// @param payoutType              what the payout pays for
/// @param payeeName               who is paid
/// @param reference               the invoice, quote or settlement reference
/// @param amount                  the amount, in dollars
/// @param dueDate                 when the payment is due
/// @param bsb                     the payee's BSB (6 digits, a dash allowed after the third)
/// @param accountNumber           the payee's account number (up to 10 digits)
/// @param declarationPayeeChecked the agent declares the payee details were checked (missing = no)
public record PayoutForm(
        PayoutType payoutType,
        @Size(max = 100) String payeeName,
        @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9 /-]*") String reference,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        LocalDate dueDate,
        @Pattern(regexp = "\\s*(\\d{3}-?\\d{3})?\\s*") String bsb,
        @Pattern(regexp = "\\s*\\d{0,10}\\s*") String accountNumber,
        Boolean declarationPayeeChecked) {
}
