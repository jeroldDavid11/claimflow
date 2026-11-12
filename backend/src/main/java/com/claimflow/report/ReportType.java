package com.claimflow.report;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The reports, as named in the address (`/api/reports/claims`) and on screen.
@Getter
@RequiredArgsConstructor
public enum ReportType {
    // Every submitted claim, with its details
    CLAIMS("claims", "Claim details", "Every submitted claim. The dates are when it was last submitted."),
    // Every submitted payout, without bank details
    PAYOUTS("payouts", "Payout details", "Every submitted payout. The dates are when it was last submitted."),
    // Every time the claims team sent a claim or payout back, with the comment
    REWORK("rework", "Rework requests", "Every time a claim or payout was sent back. The dates are when it was sent "
            + "back."),
    // Counts and totals by status
    SUMMARY("summary", "Status summary", "How many claims and payouts are in each status, with their totals. The "
            + "dates are when they were last submitted.");

    /// The report's name in the address, e.g. `claims`.
    private final String code;

    /// The report's title.
    private final String label;

    /// What the report shows, in a sentence.
    private final String description;

    /// Finds a report by its address name.
    ///
    /// @param code the address name, e.g. `rework`
    /// @return the report, or empty when there is no such report
    public static Optional<ReportType> fromCode(String code) {
        return Arrays.stream(values()).filter(type -> type.code.equals(code)).findFirst();
    }
}
