package com.claimflow.report;

import java.util.List;

/// Writes a report table as CSV for a spreadsheet: a byte-order mark (so Excel reads UTF-8), every cell in double
/// quotes, and Windows line endings.
///
/// Text cells that start with `=`, `+`, `-`, `@`, a tab or a carriage return get a leading apostrophe, so a
/// spreadsheet shows them as text instead of running them as a formula (CSV injection).
public final class CsvWriter {

    /// The UTF-8 byte-order mark.
    static final String BOM = "﻿";

    /// Characters that make a spreadsheet treat a cell as a formula.
    private static final String FORMULA_STARTS = "=+-@\t\r";

    /// Not instantiated.
    private CsvWriter() {
    }

    /// Writes the table.
    ///
    /// @param table the report table
    /// @return the CSV text, starting with the byte-order mark
    public static String write(ReportTable table) {
        StringBuilder csv = new StringBuilder(BOM);
        List<ReportTable.Column> columns = table.columns();
        for (int i = 0; i < columns.size(); i++) {
            appendCell(csv, i, columns.get(i).label(), true);
        }
        csv.append("\r\n");
        for (List<String> row : table.rows()) {
            for (int i = 0; i < row.size(); i++) {
                appendCell(csv, i, row.get(i), columns.get(i).kind() == ReportTable.Kind.TEXT);
            }
            csv.append("\r\n");
        }
        return csv.toString();
    }

    /// Adds one quoted cell.
    ///
    /// @param csv   the CSV so far
    /// @param index the cell's position in the row
    /// @param value the cell's text
    /// @param text  whether it is a text cell (guarded against formulas)
    private static void appendCell(StringBuilder csv, int index, String value, boolean text) {
        if (index > 0) {
            csv.append(',');
        }
        String safe = text ? guard(value) : value;
        csv.append('"').append(safe.replace("\"", "\"\"")).append('"');
    }

    /// Puts an apostrophe in front of text a spreadsheet would run as a formula.
    ///
    /// @param value the text
    /// @return the text, safe to open in a spreadsheet
    static String guard(String value) {
        if (!value.isEmpty() && FORMULA_STARTS.indexOf(value.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }
}
