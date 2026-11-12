package com.claimflow.report;

import java.math.BigDecimal;
import java.util.List;

/// The claims dashboard: headline figures and the breakdowns its charts draw, for submitted claims in a date
/// range (drafts are never counted).
///
/// @param submitted             how many claims were submitted
/// @param amountClaimed         their total amount claimed
/// @param awaitingDecision      how many are under review now
/// @param completed             how many were accepted
/// @param reworkRate            the share sent back at least once (0 to 1), or `null` when none were submitted
/// @param averageDaysToDecision average days from first submit to accept or cancel, or `null` when none decided
/// @param paidOut               the total of accepted payouts on these claims
/// @param byStatus              claims per status
/// @param byType                claims per claim type, with amounts claimed and paid out
/// @param byMonth               claims per month submitted (Brisbane), oldest first, no gaps
public record ClaimsDashboard(
        long submitted,
        BigDecimal amountClaimed,
        long awaitingDecision,
        long completed,
        Double reworkRate,
        Double averageDaysToDecision,
        BigDecimal paidOut,
        List<StatusSlice> byStatus,
        List<TypeSlice> byType,
        List<MonthSlice> byMonth) {

    /// Claims in one status.
    ///
    /// @param code   the status code
    /// @param label  the status as shown
    /// @param count  how many claims
    /// @param amount their total amount claimed
    public record StatusSlice(String code, String label, long count, BigDecimal amount) {
    }

    /// Claims of one type.
    ///
    /// @param code          the claim type code
    /// @param label         the claim type as shown
    /// @param count         how many claims
    /// @param amountClaimed their total amount claimed
    /// @param paidOut       the total of their accepted payouts
    public record TypeSlice(String code, String label, long count, BigDecimal amountClaimed, BigDecimal paidOut) {
    }

    /// Claims submitted in one month.
    ///
    /// @param month  the month, e.g. `2026-08`
    /// @param label  the month as shown, e.g. "Aug 2026"
    /// @param count  how many claims were submitted
    /// @param amount their total amount claimed
    public record MonthSlice(String month, String label, long count, BigDecimal amount) {
    }
}
