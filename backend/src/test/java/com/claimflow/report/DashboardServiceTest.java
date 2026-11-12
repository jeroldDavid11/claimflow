package com.claimflow.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.HistoryAction;
import com.claimflow.report.ClaimsDashboard.MonthSlice;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/// Tests for [DashboardService]'s calculations. The whole dashboard is tested against the sample data in
/// [ReportApiTest].
class DashboardServiceTest {

    /// The rework rate counts each claim once, however often it was sent back.
    @Test
    void reworkRateCountsClaimsOnce() {
        List<Claim> claims = List.of(claim(1, ClaimStatus.REWORK, "2026-10-01T00:00:00Z"),
                claim(2, ClaimStatus.UNDER_REVIEW, "2026-10-01T00:00:00Z"),
                claim(3, ClaimStatus.COMPLETED, "2026-10-01T00:00:00Z"));
        List<ActionHistory> history = List.of(row(1, HistoryAction.REWORK, "2026-10-02T00:00:00Z"),
                row(1, HistoryAction.REWORK, "2026-10-05T00:00:00Z"));

        assertEquals(0.333, DashboardService.reworkRate(claims, history));
        assertNull(DashboardService.reworkRate(List.of(), history));
    }

    /// Days to decision run from the first submit to the last accept or cancel, for decided claims only.
    @Test
    void averageDaysToDecision() {
        List<Claim> claims = List.of(claim(1, ClaimStatus.COMPLETED, null), claim(2, ClaimStatus.CANCELLED, null),
                claim(3, ClaimStatus.UNDER_REVIEW, null));
        List<ActionHistory> history = List.of(
                row(1, HistoryAction.SUBMITTED, "2026-10-01T00:00:00Z"),
                row(1, HistoryAction.SUBMITTED, "2026-10-03T00:00:00Z"),
                row(1, HistoryAction.ACCEPTED, "2026-10-11T00:00:00Z"),
                row(2, HistoryAction.SUBMITTED, "2026-10-01T00:00:00Z"),
                row(2, HistoryAction.CANCELLED, "2026-10-02T12:00:00Z"),
                row(3, HistoryAction.SUBMITTED, "2026-10-01T00:00:00Z"));

        // Claim 1: 10 days; claim 2: 1.5 days; claim 3 is not decided
        assertEquals(5.8, DashboardService.averageDaysToDecision(claims, history));
    }

    /// No decided claims means no average.
    @Test
    void averageDaysWithNoDecisions() {
        assertNull(DashboardService.averageDaysToDecision(List.of(claim(1, ClaimStatus.UNDER_REVIEW, null)),
                List.of(row(1, HistoryAction.SUBMITTED, "2026-10-01T00:00:00Z"))));
    }

    /// Months run from the first to the last month with a claim, with empty months filled in (Brisbane dates).
    @Test
    void monthsHaveNoGaps() {
        // 31 July 15:00 UTC is already 1 August in Brisbane
        List<Claim> claims = List.of(claim(1, ClaimStatus.COMPLETED, "2026-07-31T15:00:00Z"),
                claim(2, ClaimStatus.COMPLETED, "2026-10-10T00:00:00Z"));

        List<MonthSlice> months = DashboardService.byMonth(claims, null, null);

        assertEquals(List.of("2026-08", "2026-09", "2026-10"), months.stream().map(MonthSlice::month).toList());
        assertEquals(List.of(1L, 0L, 1L), months.stream().map(MonthSlice::count).toList());
        assertEquals("Aug 2026", months.getFirst().label());
        assertEquals(new BigDecimal("0.00"), months.get(1).amount());
    }

    /// A date filter sets the months shown, even when they are empty.
    @Test
    void filterSetsTheMonths() {
        List<MonthSlice> months = DashboardService.byMonth(List.of(), LocalDate.of(2026, 9, 15),
                LocalDate.of(2026, 11, 2));

        assertEquals(List.of("2026-09", "2026-10", "2026-11"), months.stream().map(MonthSlice::month).toList());
    }

    /// No claims and no full date range means no months.
    @Test
    void noClaimsNoMonths() {
        assertTrue(DashboardService.byMonth(List.of(), LocalDate.of(2026, 9, 1), null).isEmpty());
    }

    /// At most the latest 24 months are shown.
    @Test
    void monthsAreCapped() {
        List<MonthSlice> months = DashboardService.byMonth(List.of(), LocalDate.of(2020, 1, 1),
                LocalDate.of(2026, 11, 12));

        assertEquals(DashboardService.MAX_MONTHS, months.size());
        assertEquals("2024-12", months.getFirst().month());
        assertEquals("2026-11", months.getLast().month());
    }

    /// Builds a claim.
    ///
    /// @param id          the ID
    /// @param status      the status
    /// @param submittedOn when it was submitted, or `null`
    /// @return the claim
    private static Claim claim(long id, ClaimStatus status, String submittedOn) {
        Claim claim = new Claim();
        claim.setId(id);
        claim.setStatus(status);
        claim.setAmountClaimed(new BigDecimal("100.00"));
        claim.setSubmittedOn(submittedOn == null ? null : Instant.parse(submittedOn));
        return claim;
    }

    /// Builds a claim-level history row.
    ///
    /// @param claimId    the claim
    /// @param action     what was done
    /// @param actionedOn when
    /// @return the row
    private static ActionHistory row(long claimId, HistoryAction action, String actionedOn) {
        ActionHistory row = new ActionHistory();
        row.setClaimId(claimId);
        row.setAction(action);
        row.setActionedOn(Instant.parse(actionedOn));
        return row;
    }
}
