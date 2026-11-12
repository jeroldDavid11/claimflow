package com.claimflow.report;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.claim.ClaimType;
import com.claimflow.claim.FormOptions.Option;
import com.claimflow.common.BadRequestException;
import com.claimflow.config.ClockConfig;
import com.claimflow.history.ActionHistory;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.history.HistoryAction;
import com.claimflow.payout.Payout;
import com.claimflow.payout.PayoutRepository;
import com.claimflow.payout.PayoutStatus;
import com.claimflow.payout.PayoutType;
import com.claimflow.report.ReportTable.Column;
import com.claimflow.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/// Builds the reports and their CSV exports. Only the claims team and report readers may run them; drafts are
/// never included (they belong to their agent).
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    /// The claim statuses reports show (submitted claims only).
    static final List<ClaimStatus> CLAIM_STATUSES = List.of(ClaimStatus.UNDER_REVIEW, ClaimStatus.REWORK,
            ClaimStatus.COMPLETED, ClaimStatus.CANCELLED);

    /// The payout statuses reports show (submitted payouts only).
    static final List<PayoutStatus> PAYOUT_STATUSES = List.of(PayoutStatus.UNDER_REVIEW, PayoutStatus.REWORK,
            PayoutStatus.ACCEPTED, PayoutStatus.CANCELLED);

    /// Stands in for "no start date" in a time-range query.
    private static final Instant EARLIEST = Instant.EPOCH;

    /// Stands in for "no end date" in a time-range query.
    private static final Instant LATEST = Instant.parse("9999-12-31T00:00:00Z");

    /// The time stamp in export file names (Brisbane time).
    private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ClockConfig.BRISBANE);

    /// Claim database access.
    private final ClaimRepository claimRepository;

    /// The shared report queries.
    private final ReportQueries queries;

    /// Payout database access.
    private final PayoutRepository payoutRepository;

    /// History database access.
    private final ActionHistoryRepository historyRepository;

    /// Export log database access.
    private final ReportExportRepository exportRepository;

    /// The clock (Brisbane time), replaceable in tests.
    private final Clock clock;

    /// The reports, with the choices their filters offer.
    ///
    /// @param user the signed-in user
    /// @return the reports
    /// @throws AccessDeniedException when the user may not run reports
    public List<ReportDefinition> definitions(CurrentUser user) {
        requireAccess(user);
        List<Option> claimStatuses = CLAIM_STATUSES.stream().map(s -> new Option(s.name(), s.getLabel())).toList();
        List<Option> payoutStatuses = PAYOUT_STATUSES.stream().map(s -> new Option(s.name(), s.getLabel())).toList();
        List<Option> claimTypes = Arrays.stream(ClaimType.values())
                .map(t -> new Option(t.name(), t.getLabel())).toList();
        List<Option> payoutTypes = Arrays.stream(PayoutType.values())
                .map(t -> new Option(t.name(), t.getLabel())).toList();
        List<Option> kinds = Arrays.stream(RecordKind.values()).map(k -> new Option(k.name(), k.getLabel())).toList();
        return Arrays.stream(ReportType.values()).map(type -> switch (type) {
            case CLAIMS -> definition(type, claimStatuses, claimTypes);
            case PAYOUTS -> definition(type, payoutStatuses, payoutTypes);
            case REWORK -> definition(type, List.of(), kinds);
            case SUMMARY -> definition(type, List.of(), List.of());
        }).toList();
    }

    /// Runs a report.
    ///
    /// @param user   the signed-in user
    /// @param code   the report's address name, e.g. `claims`
    /// @param filter the filters
    /// @return the report table
    /// @throws AccessDeniedException when the user may not run reports
    /// @throws BadRequestException   when the report or a filter is unknown, or the dates are the wrong way round
    @Transactional(readOnly = true)
    public ReportTable run(CurrentUser user, String code, ReportFilter filter) {
        requireAccess(user);
        ReportType type = ReportType.fromCode(code)
                .orElseThrow(() -> new BadRequestException("Unknown report " + code));
        DateRange range = DateRange.of(filter.from(), filter.to());
        Instant start = range.start();
        Instant end = range.end();
        return switch (type) {
            case CLAIMS -> claimsReport(type, start, end, filter);
            case PAYOUTS -> payoutsReport(type, start, end, filter);
            case REWORK -> reworkReport(type, start, end, filter);
            case SUMMARY -> summaryReport(type, start, end, filter);
        };
    }

    /// Runs a report as a CSV file and logs the export.
    ///
    /// @param user   the signed-in user
    /// @param code   the report's address name
    /// @param filter the filters
    /// @return the file
    /// @throws AccessDeniedException when the user may not run reports
    /// @throws BadRequestException   when the report or a filter is unknown, or the dates are the wrong way round
    @Transactional
    public ReportFile export(CurrentUser user, String code, ReportFilter filter) {
        ReportTable table = run(user, code, filter);
        Instant now = clock.instant();
        ReportExport export = new ReportExport();
        export.setReport(ReportType.fromCode(code).orElseThrow());
        export.setFilters(filter.describe());
        export.setRowCount(table.rows().size());
        export.setExportedBy(user.username());
        export.setExportedOn(now);
        exportRepository.save(export);
        log.info("Report export: report={} rows={} filters={} by={}", code, table.rows().size(), filter.describe(),
                user.username());
        String fileName = "ClaimFlow-" + code + "-" + FILE_STAMP.format(now) + ".csv";
        return new ReportFile(fileName, CsvWriter.write(table), table.rows().size());
    }

    /// Claim details: every submitted claim.
    ///
    /// @param type   the report
    /// @param start  start of the submitted range, or `null`
    /// @param end    end of the submitted range (not included), or `null`
    /// @param filter the filters (status, claim type)
    /// @return the table
    private ReportTable claimsReport(ReportType type, Instant start, Instant end, ReportFilter filter) {
        ClaimStatus status = parse(filter.status(), CLAIM_STATUSES, "claim status");
        ClaimType claimType = parse(filter.type(), List.of(ClaimType.values()), "claim type");
        List<Column> columns = List.of(Column.text("Ref no"), Column.text("Status"), Column.text("Type"),
                Column.text("Policy"), Column.text("Claimant"), Column.text("Incident date"),
                Column.money("Amount claimed"), Column.text("Agent"), Column.text("Submitted"),
                Column.text("Last updated"));
        List<ClaimStatus> statuses = status == null ? CLAIM_STATUSES : List.of(status);
        List<List<String>> rows = queries.findClaims(start, end, statuses, claimType).stream()
                .map(claim -> List.of(ReportFormats.text(claim.getRefNo()), claim.getStatus().getLabel(),
                        claim.getClaimType() == null ? "" : claim.getClaimType().getLabel(),
                        ReportFormats.text(claim.getPolicyNumber()), ReportFormats.text(claim.getClaimantName()),
                        ReportFormats.date(claim.getIncidentDate()), ReportFormats.money(claim.getAmountClaimed()),
                        claim.getCreatedBy(), ReportFormats.dateTime(claim.getSubmittedOn()),
                        ReportFormats.dateTime(claim.getModifiedOn())))
                .toList();
        return new ReportTable(type.getCode(), type.getLabel(), columns, rows);
    }

    /// Payout details: every submitted payout (bank details are left out on purpose).
    ///
    /// @param type   the report
    /// @param start  start of the submitted range, or `null`
    /// @param end    end of the submitted range (not included), or `null`
    /// @param filter the filters (status, payout type)
    /// @return the table
    private ReportTable payoutsReport(ReportType type, Instant start, Instant end, ReportFilter filter) {
        PayoutStatus status = parse(filter.status(), PAYOUT_STATUSES, "payout status");
        PayoutType payoutType = parse(filter.type(), List.of(PayoutType.values()), "payout type");
        List<Payout> payouts = queries.findPayouts(start, end, status == null ? PAYOUT_STATUSES : List.of(status),
                payoutType);
        Map<Long, Claim> claims = claimsById(payouts.stream().map(Payout::getClaimId).toList());
        List<Column> columns = List.of(Column.text("Ref no"), Column.text("Claim"), Column.text("Claimant"),
                Column.text("Type"), Column.text("Payee"), Column.money("Amount"), Column.text("Due date"),
                Column.text("Status"), Column.count("Times sent back"), Column.text("Agent"),
                Column.text("Submitted"));
        List<List<String>> rows = payouts.stream().map(payout -> {
            Claim claim = claims.get(payout.getClaimId());
            return List.of(ReportFormats.text(payout.getRefNo()), claim.getRefNo(),
                    ReportFormats.text(claim.getClaimantName()),
                    payout.getPayoutType() == null ? "" : payout.getPayoutType().getLabel(),
                    ReportFormats.text(payout.getPayeeName()), ReportFormats.money(payout.getAmount()),
                    ReportFormats.date(payout.getDueDate()), payout.getStatus().getLabel(),
                    String.valueOf(payout.getReworkCount()), payout.getCreatedBy(),
                    ReportFormats.dateTime(payout.getSubmittedOn()));
        }).toList();
        return new ReportTable(type.getCode(), type.getLabel(), columns, rows);
    }

    /// Rework requests: every time the claims team sent a claim or payout back.
    ///
    /// @param type   the report
    /// @param start  start of the range, or `null`
    /// @param end    end of the range (not included), or `null`
    /// @param filter the filters (record kind)
    /// @return the table
    private ReportTable reworkReport(ReportType type, Instant start, Instant end, ReportFilter filter) {
        RecordKind kind = parse(filter.type(), List.of(RecordKind.values()), "record kind");
        List<ActionHistory> history = historyRepository
                .findByActionAndActionedOnGreaterThanEqualAndActionedOnLessThanOrderByActionedOnDesc(
                        HistoryAction.REWORK, start == null ? EARLIEST : start, end == null ? LATEST : end)
                .stream()
                .filter(row -> kind == null || kindOf(row) == kind)
                .toList();
        Map<Long, Claim> claims = claimsById(history.stream().map(ActionHistory::getClaimId).toList());
        Map<Long, Payout> payouts = payoutRepository.findAllById(
                        history.stream().map(ActionHistory::getPayoutId).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(Payout::getId, Function.identity()));
        List<Column> columns = List.of(Column.text("Sent back"), Column.text("Record"), Column.text("Ref no"),
                Column.text("Claim"), Column.text("Agent"), Column.text("Sent back by"), Column.text("Comment"),
                Column.text("Status now"));
        List<List<String>> rows = history.stream().map(row -> {
            Claim claim = claims.get(row.getClaimId());
            Payout payout = row.getPayoutId() == null ? null : payouts.get(row.getPayoutId());
            String refNo = payout == null ? claim.getRefNo() : payout.getRefNo();
            String statusNow = payout == null ? claim.getStatus().getLabel() : payout.getStatus().getLabel();
            return List.of(ReportFormats.dateTime(row.getActionedOn()), kindOf(row).getLabel(),
                    ReportFormats.text(refNo), claim.getRefNo(), claim.getCreatedBy(), row.getActionedBy(),
                    ReportFormats.text(row.getComments()), statusNow);
        }).toList();
        return new ReportTable(type.getCode(), type.getLabel(), columns, rows);
    }

    /// Status summary: how many submitted claims and payouts are in each status, with their totals.
    ///
    /// @param type   the report
    /// @param start  start of the submitted range, or `null`
    /// @param end    end of the submitted range (not included), or `null`
    /// @param filter the filters (none apply; a status or type is refused)
    /// @return the table
    private ReportTable summaryReport(ReportType type, Instant start, Instant end, ReportFilter filter) {
        parse(filter.status(), List.<ClaimStatus>of(), "status");
        parse(filter.type(), List.<ClaimType>of(), "type");
        List<List<String>> rows = new ArrayList<>();
        Map<ClaimStatus, List<Claim>> claims = queries.findClaims(start, end, CLAIM_STATUSES, null).stream()
                .collect(Collectors.groupingBy(Claim::getStatus));
        for (ClaimStatus status : CLAIM_STATUSES) {
            List<Claim> group = claims.getOrDefault(status, List.of());
            rows.add(List.of(RecordKind.CLAIM.getLabel(), status.getLabel(), String.valueOf(group.size()),
                    ReportFormats.money(total(group.stream().map(Claim::getAmountClaimed).toList()))));
        }
        Map<PayoutStatus, List<Payout>> payouts = queries.findPayouts(start, end, PAYOUT_STATUSES, null).stream()
                .collect(Collectors.groupingBy(Payout::getStatus));
        for (PayoutStatus status : PAYOUT_STATUSES) {
            List<Payout> group = payouts.getOrDefault(status, List.of());
            rows.add(List.of(RecordKind.PAYOUT.getLabel(), status.getLabel(), String.valueOf(group.size()),
                    ReportFormats.money(total(group.stream().map(Payout::getAmount).toList()))));
        }
        List<Column> columns = List.of(Column.text("Record"), Column.text("Status"), Column.count("Count"),
                Column.money("Total"));
        return new ReportTable(type.getCode(), type.getLabel(), columns, rows);
    }

    /// Loads claims by ID.
    ///
    /// @param ids the IDs (repeats allowed)
    /// @return the claims by ID
    private Map<Long, Claim> claimsById(List<Long> ids) {
        return claimRepository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toMap(Claim::getId, Function.identity()));
    }

    /// Refuses users who may not run reports.
    ///
    /// @param user the signed-in user
    /// @throws AccessDeniedException when the user is an agent
    static void requireAccess(CurrentUser user) {
        if (!user.role().isSeesAllClaims()) {
            throw new AccessDeniedException("Only the claims team and report readers run reports");
        }
    }

    /// Builds a report definition.
    ///
    /// @param type     the report
    /// @param statuses its status choices
    /// @param types    its type choices
    /// @return the definition
    private static ReportDefinition definition(ReportType type, List<Option> statuses, List<Option> types) {
        return new ReportDefinition(type.getCode(), type.getLabel(), type.getDescription(), statuses, types);
    }

    /// Reads an optional filter value that must be one of the report's choices.
    ///
    /// @param value   the value sent, or `null` / blank for none
    /// @param allowed the choices
    /// @param what    what the value is, for the log
    /// @param <E>     the choice type
    /// @return the choice, or `null` for none
    /// @throws BadRequestException when the value is not one of the choices
    static <E extends Enum<E>> E parse(String value, List<E> allowed, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return allowed.stream()
                .filter(choice -> choice.name().equals(value))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Unknown " + what + " " + value));
    }

    /// Whether a history row is about a claim or one of its payouts.
    ///
    /// @param row the history row
    /// @return the kind
    private static RecordKind kindOf(ActionHistory row) {
        return row.getPayoutId() == null ? RecordKind.CLAIM : RecordKind.PAYOUT;
    }

    /// Adds up amounts, skipping missing ones.
    ///
    /// @param amounts the amounts
    /// @return the total
    private static BigDecimal total(List<BigDecimal> amounts) {
        return amounts.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
