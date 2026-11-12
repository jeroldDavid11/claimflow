package com.claimflow.report;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.claim.ClaimType;
import com.claimflow.config.ClockConfig;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.history.HistoryAction;
import com.claimflow.payout.Payout;
import com.claimflow.payout.PayoutRepository;
import com.claimflow.payout.PayoutStatus;
import com.claimflow.report.ClaimsDashboard.MonthSlice;
import com.claimflow.report.ClaimsDashboard.StatusSlice;
import com.claimflow.report.ClaimsDashboard.TypeSlice;
import com.claimflow.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/// Builds the claims dashboard for the claims team and report readers. It counts submitted claims only (drafts
/// belong to their agent), filtered by the date they were last submitted.
@Service
@RequiredArgsConstructor
public class DashboardService {

    /// At most this many months are charted (the most recent ones).
    static final int MAX_MONTHS = 24;

    /// Month labels, e.g. "Aug 2026".
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    /// Seconds in a day.
    private static final double SECONDS_PER_DAY = 86_400.0;

    /// The shared report queries.
    private final ReportQueries queries;

    /// Payout database access.
    private final PayoutRepository payoutRepository;

    /// History database access.
    private final ActionHistoryRepository historyRepository;

    /// Builds the dashboard.
    ///
    /// @param user the signed-in user
    /// @param from first submitted date included, or `null`
    /// @param to   last submitted date included, or `null`
    /// @return the dashboard
    /// @throws org.springframework.security.access.AccessDeniedException when the user may not see reports
    @Transactional(readOnly = true)
    public ClaimsDashboard claims(CurrentUser user, LocalDate from, LocalDate to) {
        ReportService.requireAccess(user);
        DateRange range = DateRange.of(from, to);
        List<Claim> claims = queries.findClaims(range.start(), range.end(), ReportService.CLAIM_STATUSES, null);
        List<Long> ids = claims.stream().map(Claim::getId).toList();
        List<Payout> accepted = ids.isEmpty() ? List.of()
                : payoutRepository.findByClaimIdInAndStatus(ids, PayoutStatus.ACCEPTED);
        List<ActionHistory> history = ids.isEmpty() ? List.of()
                : historyRepository.findByClaimIdInAndPayoutIdIsNullAndActionIn(ids, Set.of(HistoryAction.SUBMITTED,
                        HistoryAction.REWORK, HistoryAction.ACCEPTED, HistoryAction.CANCELLED));

        return new ClaimsDashboard(claims.size(), total(claims.stream().map(Claim::getAmountClaimed).toList()),
                count(claims, ClaimStatus.UNDER_REVIEW), count(claims, ClaimStatus.COMPLETED),
                reworkRate(claims, history), averageDaysToDecision(claims, history),
                total(accepted.stream().map(Payout::getAmount).toList()), byStatus(claims),
                byType(claims, accepted), byMonth(claims, from, to));
    }

    /// The share of claims sent back at least once.
    ///
    /// @param claims  the claims
    /// @param history their claim-level history
    /// @return the share (0 to 1, three decimals), or `null` when there are no claims
    static Double reworkRate(List<Claim> claims, List<ActionHistory> history) {
        if (claims.isEmpty()) {
            return null;
        }
        long reworked = history.stream().filter(row -> row.getAction() == HistoryAction.REWORK)
                .map(ActionHistory::getClaimId).distinct().count();
        return Math.round(reworked * 1000.0 / claims.size()) / 1000.0;
    }

    /// The average time from a claim's first submit to its accept or cancel decision.
    ///
    /// @param claims  the claims
    /// @param history their claim-level history
    /// @return the average in days (one decimal), or `null` when none has been decided
    static Double averageDaysToDecision(List<Claim> claims, List<ActionHistory> history) {
        Map<Long, List<ActionHistory>> byClaim = history.stream()
                .collect(Collectors.groupingBy(ActionHistory::getClaimId));
        List<Double> days = new ArrayList<>();
        for (Claim claim : claims) {
            if (claim.getStatus() != ClaimStatus.COMPLETED && claim.getStatus() != ClaimStatus.CANCELLED) {
                continue;
            }
            List<ActionHistory> rows = byClaim.getOrDefault(claim.getId(), List.of());
            Instant submitted = rows.stream().filter(row -> row.getAction() == HistoryAction.SUBMITTED)
                    .map(ActionHistory::getActionedOn).min(Comparator.naturalOrder()).orElse(null);
            Instant decided = rows.stream()
                    .filter(row -> row.getAction() == HistoryAction.ACCEPTED
                            || row.getAction() == HistoryAction.CANCELLED)
                    .map(ActionHistory::getActionedOn).max(Comparator.naturalOrder()).orElse(null);
            if (submitted != null && decided != null && !decided.isBefore(submitted)) {
                days.add(Duration.between(submitted, decided).toSeconds() / SECONDS_PER_DAY);
            }
        }
        if (days.isEmpty()) {
            return null;
        }
        double average = days.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        return Math.round(average * 10) / 10.0;
    }

    /// Claims per status, in workflow order, every status listed.
    ///
    /// @param claims the claims
    /// @return the slices
    private static List<StatusSlice> byStatus(List<Claim> claims) {
        return ReportService.CLAIM_STATUSES.stream().map(status -> {
            List<Claim> group = claims.stream().filter(claim -> claim.getStatus() == status).toList();
            return new StatusSlice(status.name(), status.getLabel(), group.size(),
                    total(group.stream().map(Claim::getAmountClaimed).toList()));
        }).toList();
    }

    /// Claims per type, every type listed, with amounts claimed and paid out.
    ///
    /// @param claims   the claims
    /// @param accepted their accepted payouts
    /// @return the slices
    private static List<TypeSlice> byType(List<Claim> claims, List<Payout> accepted) {
        Map<Long, Claim> claimsById = claims.stream().collect(Collectors.toMap(Claim::getId, Function.identity()));
        return Arrays.stream(ClaimType.values()).map(type -> {
            List<Claim> group = claims.stream().filter(claim -> claim.getClaimType() == type).toList();
            BigDecimal paid = total(accepted.stream()
                    .filter(payout -> claimsById.get(payout.getClaimId()).getClaimType() == type)
                    .map(Payout::getAmount).toList());
            return new TypeSlice(type.name(), type.getLabel(), group.size(),
                    total(group.stream().map(Claim::getAmountClaimed).toList()), paid);
        }).toList();
    }

    /// Claims per month submitted, with no gaps: from the filter's months when set, otherwise from the first to
    /// the last month with a claim; at most the latest [#MAX_MONTHS].
    ///
    /// @param claims the claims
    /// @param from   the filter's first date, or `null`
    /// @param to     the filter's last date, or `null`
    /// @return the slices, oldest first
    static List<MonthSlice> byMonth(List<Claim> claims, LocalDate from, LocalDate to) {
        Map<YearMonth, List<Claim>> byMonth = claims.stream().filter(claim -> claim.getSubmittedOn() != null)
                .collect(Collectors.groupingBy(claim -> YearMonth.from(
                        claim.getSubmittedOn().atZone(ClockConfig.BRISBANE))));
        if (byMonth.isEmpty() && (from == null || to == null)) {
            return List.of();
        }
        YearMonth first = from != null ? YearMonth.from(from) : byMonth.keySet().stream().min(Comparator.naturalOrder())
                .orElseThrow();
        YearMonth last = to != null ? YearMonth.from(to) : byMonth.keySet().stream().max(Comparator.naturalOrder())
                .orElseThrow();
        if (first.plusMonths(MAX_MONTHS - 1L).isBefore(last)) {
            first = last.minusMonths(MAX_MONTHS - 1L);
        }
        List<MonthSlice> slices = new ArrayList<>();
        for (YearMonth month = first; !month.isAfter(last); month = month.plusMonths(1)) {
            List<Claim> group = byMonth.getOrDefault(month, List.of());
            slices.add(new MonthSlice(month.toString(), MONTH_LABEL.format(month), group.size(),
                    total(group.stream().map(Claim::getAmountClaimed).toList())));
        }
        return slices;
    }

    /// How many claims have a status.
    ///
    /// @param claims the claims
    /// @param status the status
    /// @return the count
    private static long count(List<Claim> claims, ClaimStatus status) {
        return claims.stream().filter(claim -> claim.getStatus() == status).count();
    }

    /// Adds up amounts, skipping missing ones, to two decimals.
    ///
    /// @param amounts the amounts
    /// @return the total
    private static BigDecimal total(List<BigDecimal> amounts) {
        return amounts.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }
}
