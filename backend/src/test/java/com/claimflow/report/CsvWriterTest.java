package com.claimflow.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.claimflow.report.ReportTable.Column;
import java.util.List;
import org.junit.jupiter.api.Test;

/// Tests for [CsvWriter]: quoting, line endings, the byte-order mark and the CSV-injection guard.
class CsvWriterTest {

    /// Headings and cells are quoted, quotes are doubled, lines end with CRLF, and the file starts with a BOM.
    @Test
    void writesQuotedCellsWithCrlf() {
        ReportTable table = new ReportTable("claims", "Claim details",
                List.of(Column.text("Claimant"), Column.money("Amount")),
                List.of(List.of("Zoe \"Zed\" Hall", "5400.00"), List.of("", "")));

        String csv = CsvWriter.write(table);

        assertTrue(csv.startsWith(CsvWriter.BOM));
        assertEquals("\"Claimant\",\"Amount\"\r\n\"Zoe \"\"Zed\"\" Hall\",\"5400.00\"\r\n\"\",\"\"\r\n",
                csv.substring(1));
    }

    /// Text that a spreadsheet would run as a formula gets an apostrophe in front.
    @Test
    void guardsFormulas() {
        assertEquals("'=HYPERLINK(\"x\")", CsvWriter.guard("=HYPERLINK(\"x\")"));
        assertEquals("'+61 400 000 000", CsvWriter.guard("+61 400 000 000"));
        assertEquals("'-2", CsvWriter.guard("-2"));
        assertEquals("'@SUM(A1)", CsvWriter.guard("@SUM(A1)"));
        assertEquals("'\tx", CsvWriter.guard("\tx"));
        assertEquals("Fine = ok", CsvWriter.guard("Fine = ok"));
        assertEquals("", CsvWriter.guard(""));
    }

    /// Money and count cells are numbers and are not guarded (a negative amount stays a number).
    @Test
    void doesNotGuardNumbers() {
        ReportTable table = new ReportTable("summary", "Status summary",
                List.of(Column.text("Note"), Column.money("Total")), List.of(List.of("-x", "-200.00")));

        assertTrue(CsvWriter.write(table).endsWith("\"'-x\",\"-200.00\"\r\n"));
    }
}
