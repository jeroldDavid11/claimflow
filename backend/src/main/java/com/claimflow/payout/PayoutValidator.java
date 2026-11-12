package com.claimflow.payout;

import com.claimflow.common.Problem;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/// The submit checks for a payout, step by step, plus the check before the claims team may accept it.
public final class PayoutValidator {

    /// Step 1: payout and payee.
    public static final int STEP_DETAILS = 1;

    /// Step 2: documents.
    public static final int STEP_DOCUMENTS = 2;

    /// Step 3: agent checklist.
    public static final int STEP_CHECKLIST = 3;

    /// Step 4: decision and history.
    public static final int STEP_DECISION = 4;

    /// A stored BSB: `123-456`.
    private static final Pattern BSB = Pattern.compile("\\d{3}-\\d{3}");

    /// A stored account number: 6 to 10 digits.
    private static final Pattern ACCOUNT = Pattern.compile("\\d{6,10}");

    /// Not instantiated: the checks are static.
    private PayoutValidator() {
    }

    /// Checks a payout before it is submitted.
    ///
    /// @param payout    the payout
    /// @param today     today's date in Brisbane (the due date cannot be earlier)
    /// @param remaining how much of the amount claimed is left after the claim's other active payouts
    /// @return the problems, in step order; empty when the payout can be submitted
    public static List<Problem> check(Payout payout, LocalDate today, BigDecimal remaining) {
        List<Problem> problems = new ArrayList<>();
        checkDetails(payout, today, remaining, problems);
        checkDocuments(payout, problems);
        if (!payout.isDeclarationPayeeChecked()) {
            problems.add(new Problem(STEP_CHECKLIST, "declarationPayeeChecked",
                    "Confirm you checked the payee and bank details against the documents."));
        }
        return problems;
    }

    /// Checks that every document the payout type needs has been accepted, before the payout is accepted.
    ///
    /// @param payout the payout
    /// @return the problems; empty when it may be accepted
    public static List<Problem> checkAccept(Payout payout) {
        List<Problem> problems = new ArrayList<>();
        for (PayoutDocType type : PayoutDocType.forType(payout.getPayoutType())) {
            boolean accepted = payout.getDocuments().stream()
                    .anyMatch(document -> document.documentType() == type
                            && document.decision() == DocumentDecision.ACCEPTED);
            if (!accepted) {
                problems.add(new Problem(STEP_DOCUMENTS, "documents." + type.name(),
                        "Accept \"" + type.getLabel() + "\" before accepting the payout."));
            }
        }
        return problems;
    }

    /// Step 1: type, payee, amount (within what is left on the claim), due date and bank details.
    ///
    /// @param payout    the payout
    /// @param today     today's date
    /// @param remaining what is left on the claim
    /// @param problems  where to add problems
    private static void checkDetails(Payout payout, LocalDate today, BigDecimal remaining, List<Problem> problems) {
        if (payout.getPayoutType() == null) {
            problems.add(new Problem(STEP_DETAILS, "payoutType", "Choose what the payout is for."));
        }
        if (isBlank(payout.getPayeeName())) {
            problems.add(new Problem(STEP_DETAILS, "payeeName", "Enter who is paid."));
        }
        BigDecimal amount = payout.getAmount();
        if (amount == null || amount.signum() <= 0) {
            problems.add(new Problem(STEP_DETAILS, "amount", "Enter the amount (more than $0)."));
        } else if (amount.compareTo(remaining) > 0) {
            problems.add(new Problem(STEP_DETAILS, "amount",
                    "The amount is more than the " + money(remaining) + " left on the claim."));
        }
        if (payout.getDueDate() == null) {
            problems.add(new Problem(STEP_DETAILS, "dueDate", "Enter the due date."));
        } else if (payout.getDueDate().isBefore(today)) {
            problems.add(new Problem(STEP_DETAILS, "dueDate", "The due date cannot be in the past."));
        }
        if (payout.getBsb() == null || !BSB.matcher(payout.getBsb()).matches()) {
            problems.add(new Problem(STEP_DETAILS, "bsb", "Enter the 6-digit BSB."));
        }
        if (payout.getAccountNumber() == null || !ACCOUNT.matcher(payout.getAccountNumber()).matches()) {
            problems.add(new Problem(STEP_DETAILS, "accountNumber", "Enter the account number (6 to 10 digits)."));
        }
    }

    /// Step 2: every document the payout type needs has a file, and none is still "not accepted".
    ///
    /// @param payout   the payout
    /// @param problems where to add problems
    private static void checkDocuments(Payout payout, List<Problem> problems) {
        if (payout.getPayoutType() == null) {
            problems.add(new Problem(STEP_DOCUMENTS, "documents",
                    "Choose what the payout is for first to see the documents it needs."));
            return;
        }
        for (PayoutDocType type : PayoutDocType.forType(payout.getPayoutType())) {
            PayoutDocument document = payout.getDocuments().stream()
                    .filter(d -> d.documentType() == type).findFirst().orElse(null);
            if (document == null) {
                problems.add(new Problem(STEP_DOCUMENTS, "documents." + type.name(),
                        "Upload \"" + type.getLabel() + "\"."));
            } else if (document.decision() == DocumentDecision.NOT_ACCEPTED) {
                problems.add(new Problem(STEP_DOCUMENTS, "documents." + type.name(),
                        "Replace \"" + type.getLabel() + "\": the claims team did not accept it."));
            }
        }
    }

    /// Dollars as shown to users, e.g. "$1,250.50".
    ///
    /// @param amount the amount
    /// @return the amount in Australian dollars
    static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-AU")).format(amount);
    }

    /// Whether a text value is missing.
    ///
    /// @param value the value
    /// @return `true` when it is `null` or only spaces
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
