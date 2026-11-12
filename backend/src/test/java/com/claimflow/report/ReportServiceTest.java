package com.claimflow.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.common.BadRequestException;
import com.claimflow.config.ClockConfig;
import com.claimflow.history.ActionHistoryRepository;
import com.claimflow.payout.PayoutRepository;
import com.claimflow.security.CurrentUser;
import com.claimflow.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

/// Tests for [ReportService]'s rules that need no database: who may run reports and which filters are refused.
/// The reports' contents are tested against the sample data in [ReportApiTest].
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    /// An agent.
    private static final CurrentUser AGENT = new CurrentUser("agent1", Role.AGENT);

    /// A report reader.
    private static final CurrentUser REPORT_READER = new CurrentUser("reader1", Role.REPORT_READER);

    /// The mocked claim database access.
    @Mock
    private ClaimRepository claimRepository;

    /// The mocked payout database access.
    @Mock
    private PayoutRepository payoutRepository;

    /// The mocked history database access.
    @Mock
    private ActionHistoryRepository historyRepository;

    /// The mocked export log.
    @Mock
    private ReportExportRepository exportRepository;

    /// The service under test.
    private ReportService reportService;

    /// Creates the service with the mocks and a fixed clock.
    @BeforeEach
    void setUp() {
        reportService = new ReportService(claimRepository, new ReportQueries(claimRepository, payoutRepository),
                payoutRepository, historyRepository, exportRepository,
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ClockConfig.BRISBANE));
    }

    /// Agents may not list, run or export reports, and nothing is read or logged.
    @Test
    void agentsAreRefused() {
        ReportFilter none = new ReportFilter(null, null, null, null);

        assertThrows(AccessDeniedException.class, () -> reportService.definitions(AGENT));
        assertThrows(AccessDeniedException.class, () -> reportService.run(AGENT, "claims", none));
        assertThrows(AccessDeniedException.class, () -> reportService.export(AGENT, "claims", none));
        verifyNoInteractions(claimRepository, payoutRepository, historyRepository, exportRepository);
    }

    /// The four reports are listed with their filter choices; drafts are never a status choice.
    @Test
    void definitionsListTheReports() {
        List<ReportDefinition> definitions = reportService.definitions(REPORT_READER);

        assertEquals(List.of("claims", "payouts", "rework", "summary"),
                definitions.stream().map(ReportDefinition::code).toList());
        assertEquals(4, definitions.getFirst().statuses().size());
        assertTrue(definitions.getFirst().statuses().stream().noneMatch(option -> option.code().equals("DRAFT")));
        assertEquals(List.of("CLAIM", "PAYOUT"),
                definitions.get(2).types().stream().map(option -> option.code()).toList());
        assertTrue(definitions.get(3).statuses().isEmpty());
    }

    /// An unknown report is a bad request.
    @Test
    void unknownReportIsRefused() {
        assertThrows(BadRequestException.class,
                () -> reportService.run(REPORT_READER, "boats", new ReportFilter(null, null, null, null)));
    }

    /// Dates the wrong way round are a bad request; the same day twice is fine.
    @Test
    void datesMustBeInOrder() {
        LocalDate day = LocalDate.of(2026, 10, 1);

        assertThrows(BadRequestException.class,
                () -> reportService.run(REPORT_READER, "claims", new ReportFilter(day, day.minusDays(1), null, null)));
        assertTrue(reportService.run(REPORT_READER, "claims", new ReportFilter(day, day, null, null)).rows()
                .isEmpty());
    }

    /// Filter values must be one of the report's choices; blank means none.
    @Test
    void parseAcceptsOnlyTheChoices() {
        List<ClaimStatus> allowed = ReportService.CLAIM_STATUSES;

        assertEquals(ClaimStatus.REWORK, ReportService.parse("REWORK", allowed, "status"));
        assertNull(ReportService.parse(null, allowed, "status"));
        assertNull(ReportService.parse(" ", allowed, "status"));
        assertThrows(BadRequestException.class, () -> ReportService.parse("DRAFT", allowed, "status"));
    }
}
