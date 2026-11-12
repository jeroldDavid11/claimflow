package com.claimflow.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/// Tests for [ReportFormats] and [ReportFilter#describe()].
class ReportFormatsTest {

    /// Dates are day/month/year; missing is empty.
    @Test
    void dates() {
        assertEquals("14/08/2026", ReportFormats.date(LocalDate.of(2026, 8, 14)));
        assertEquals("", ReportFormats.date(null));
    }

    /// Times are in Brisbane (UTC+10), so late UTC is the next day.
    @Test
    void timesAreInBrisbane() {
        assertEquals("03/09/2026 00:30", ReportFormats.dateTime(Instant.parse("2026-09-02T14:30:00Z")));
        assertEquals("", ReportFormats.dateTime(null));
    }

    /// Amounts are plain numbers with two decimals, so a spreadsheet can add them up.
    @Test
    void money() {
        assertEquals("4850.00", ReportFormats.money(new BigDecimal("4850")));
        assertEquals("7325.50", ReportFormats.money(new BigDecimal("7325.5")));
        assertEquals("12780.00", ReportFormats.money(new BigDecimal("12780.004")));
        assertEquals("", ReportFormats.money(null));
    }

    /// Text keeps its value; missing is empty.
    @Test
    void text() {
        assertEquals("x", ReportFormats.text("x"));
        assertEquals("", ReportFormats.text(null));
    }

    /// The export log lists only the filters that were set.
    @Test
    void filterDescription() {
        assertEquals("none", new ReportFilter(null, null, null, null).describe());
        assertEquals("from=2026-10-01;status=REWORK",
                new ReportFilter(LocalDate.of(2026, 10, 1), null, "REWORK", null).describe());
        assertEquals("from=2026-10-01;to=2026-10-31;status=REWORK;type=MOTOR",
                new ReportFilter(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), "REWORK", "MOTOR").describe());
    }
}
