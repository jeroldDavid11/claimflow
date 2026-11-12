package com.claimflow.report;

import static com.claimflow.CsrfSupport.withCsrf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/// Tests the reports API end to end against the sample data (16 claims, 13 of them submitted; 6 payouts, 5 of
/// them submitted). Each test runs in a transaction that is rolled back, so the export log starts empty.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReportApiTest {

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// The export log, to check exports are recorded.
    @Autowired
    private ReportExportRepository exportRepository;

    /// The report list for a report reader.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void definitions() throws Exception {
        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("claims", "payouts", "rework", "summary")))
                .andExpect(jsonPath("$[0].types", hasSize(5)));
    }

    /// Claim details: every submitted claim, newest submission first, no drafts.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void claimDetails() throws Exception {
        mockMvc.perform(get("/api/reports/claims"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Claim details")))
                .andExpect(jsonPath("$.columns[6].kind", is("MONEY")))
                .andExpect(jsonPath("$.rows", hasSize(13)))
                .andExpect(jsonPath("$.rows[0][0]", is("CF-000013")))
                .andExpect(jsonPath("$.rows[*][1]", everyItem(matchesPattern("Under review|Rework|Completed"
                        + "|Cancelled"))));
    }

    /// Claim details filtered by status, type and submitted dates.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void claimDetailsFiltered() throws Exception {
        mockMvc.perform(get("/api/reports/claims").param("status", "REWORK"))
                .andExpect(jsonPath("$.rows[*][0]", contains("CF-000016", "CF-000007", "CF-000006")));
        mockMvc.perform(get("/api/reports/claims").param("type", "MOTOR"))
                .andExpect(jsonPath("$.rows", hasSize(3)));
        // Submitted on or after 1 October 2026 (Brisbane): CF-000003, 4, 5, 7, 13 and 16
        mockMvc.perform(get("/api/reports/claims").param("from", "2026-10-01"))
                .andExpect(jsonPath("$.rows", hasSize(6)));
        mockMvc.perform(get("/api/reports/claims").param("from", "2026-10-01").param("to", "2026-10-04"))
                .andExpect(jsonPath("$.rows[*][0]", contains("CF-000003", "CF-000007", "CF-000004")));
    }

    /// Payout details: the 5 submitted payouts, without bank details.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void payoutDetails() throws Exception {
        mockMvc.perform(get("/api/reports/payouts"))
                .andExpect(jsonPath("$.rows", hasSize(5)))
                .andExpect(jsonPath("$.columns[*].label", contains("Ref no", "Claim", "Claimant", "Type", "Payee",
                        "Amount", "Due date", "Status", "Times sent back", "Agent", "Submitted")));
        mockMvc.perform(get("/api/reports/payouts").param("status", "REWORK"))
                .andExpect(jsonPath("$.rows[0]", contains("PO-000003", "CF-000002", "Liam Nguyen",
                        "Pay a repairer or supplier", "Coastal Roofing Pty Ltd", "18400.00", "15/12/2026", "Rework",
                        "1", "agent2", "21/09/2026 13:00")));
    }

    /// Rework requests: the 3 claims and 1 payout sent back, with the comments; filtered by record kind.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void reworkRequests() throws Exception {
        mockMvc.perform(get("/api/reports/rework"))
                .andExpect(jsonPath("$.rows", hasSize(4)));
        mockMvc.perform(get("/api/reports/rework").param("type", "PAYOUT"))
                .andExpect(jsonPath("$.rows[0]", contains("24/09/2026 15:00", "Payout", "PO-000003", "CF-000002",
                        "agent2", "claims1", "The bank details are not on the roofer's letterhead.", "Rework")));
    }

    /// Status summary: counts and totals per status, for claims and payouts.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void statusSummary() throws Exception {
        mockMvc.perform(get("/api/reports/summary"))
                .andExpect(jsonPath("$.rows", hasSize(8)))
                .andExpect(jsonPath("$.rows[0]", contains("Claim", "Under review", "4", "21075.50")))
                .andExpect(jsonPath("$.rows[4]", contains("Payout", "Under review", "2", "13230.00")));
    }

    /// The claims dashboard over all the sample data (figures worked out by hand from `data.sql`).
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void dashboard() throws Exception {
        mockMvc.perform(get("/api/reports/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submitted", is(13)))
                .andExpect(jsonPath("$.amountClaimed", is(78280.5)))
                .andExpect(jsonPath("$.awaitingDecision", is(4)))
                .andExpect(jsonPath("$.completed", is(4)))
                // CF-000006, 7 and 16 were sent back: 3 of 13
                .andExpect(jsonPath("$.reworkRate", is(0.231)))
                // 4 completed and 2 cancelled claims, submit to decision: 87.26 days / 6
                .andExpect(jsonPath("$.averageDaysToDecision", is(14.5)))
                .andExpect(jsonPath("$.paidOut", is(4200.0)))
                .andExpect(jsonPath("$.byStatus[*].count", contains(4, 3, 4, 2)))
                .andExpect(jsonPath("$.byType[0].label", is("Motor")))
                .andExpect(jsonPath("$.byType[0].count", is(3)))
                .andExpect(jsonPath("$.byType[0].paidOut", is(4200.0)))
                .andExpect(jsonPath("$.byMonth[*].label", contains("Jun 2026", "Jul 2026", "Aug 2026", "Sep 2026",
                        "Oct 2026", "Nov 2026")))
                .andExpect(jsonPath("$.byMonth[*].count", contains(1, 1, 3, 2, 5, 1)));
    }

    /// The dashboard follows the date filter, and refuses agents and reversed dates.
    @Test
    void dashboardFilterAndRefusals() throws Exception {
        mockMvc.perform(get("/api/reports/dashboard").param("from", "2026-10-01")
                        .with(user("claims1").roles("CLAIMS_TEAM")))
                .andExpect(jsonPath("$.submitted", is(6)))
                .andExpect(jsonPath("$.byMonth[*].month", contains("2026-10", "2026-11")));
        mockMvc.perform(get("/api/reports/dashboard").param("from", "2026-10-02").param("to", "2026-10-01")
                        .with(user("claims1").roles("CLAIMS_TEAM")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/dashboard").with(user("agent1").roles("AGENT")))
                .andExpect(status().isForbidden());
    }

    /// The CSV export is a UTF-8 download with a dated file name, and the export is logged.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void exportDownloadsAndLogs() throws Exception {
        byte[] body = mockMvc.perform(withCsrf(mockMvc, post("/api/reports/claims/export")).param("status",
                        "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", startsWith("text/csv")))
                .andExpect(header().string("Content-Disposition",
                        matchesPattern("attachment; filename=\"ClaimFlow-claims-\\d{8}-\\d{6}\\.csv\"")))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(body, StandardCharsets.UTF_8);

        assertTrue(csv.startsWith(CsvWriter.BOM + "\"Ref no\",\"Status\","));
        assertEquals(5, csv.split("\r\n").length);
        List<ReportExport> exports = exportRepository.findByExportedByOrderByExportedOnDesc("reader1");
        assertEquals(1, exports.size());
        assertEquals(ReportType.CLAIMS, exports.getFirst().getReport());
        assertEquals("status=COMPLETED", exports.getFirst().getFilters());
        assertEquals(4, exports.getFirst().getRowCount());
    }

    /// Export needs the CSRF token.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void exportNeedsCsrf() throws Exception {
        mockMvc.perform(post("/api/reports/claims/export"))
                .andExpect(status().isForbidden());
    }

    /// Agents are refused every report address.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void agentsAreRefused() throws Exception {
        mockMvc.perform(get("/api/reports")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/claims")).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, post("/api/reports/claims/export"))).andExpect(status().isForbidden());
    }

    /// Bad filters are bad requests with a generic message: unknown report, drafts, lower case, dates reversed.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void badFiltersAreRefused() throws Exception {
        mockMvc.perform(get("/api/reports/boats"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("The request is not valid.")));
        mockMvc.perform(get("/api/reports/claims").param("status", "DRAFT"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/claims").param("status", "rework"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/claims").param("from", "2026-10-02").param("to", "2026-10-01"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/claims").param("from", "01/10/2026"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/summary").param("status", "REWORK"))
                .andExpect(status().isBadRequest());
    }
}
