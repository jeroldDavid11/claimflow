package com.claimflow.report;

import java.util.List;

/// A report's result: its columns and rows, already formatted as text (dd/mm/yyyy dates, Brisbane times, plain
/// two-decimal amounts). The screen and the CSV export use the same table, so they always agree.
///
/// @param report  the report's address name, e.g. `claims`
/// @param title   the report's title
/// @param columns the columns
/// @param rows    the rows, one text cell per column (empty text for no value)
public record ReportTable(String report, String title, List<Column> columns, List<List<String>> rows) {

    /// What a column holds, so the screen can align and format it.
    public enum Kind {
        // Plain text (also dates and times)
        TEXT,
        // Dollars as a plain number with two decimals, e.g. 4850.00
        MONEY,
        // A whole number
        COUNT
    }

    /// One column.
    ///
    /// @param label the heading
    /// @param kind  what it holds
    public record Column(String label, Kind kind) {

        /// A text column.
        ///
        /// @param label the heading
        /// @return the column
        public static Column text(String label) {
            return new Column(label, Kind.TEXT);
        }

        /// A money column.
        ///
        /// @param label the heading
        /// @return the column
        public static Column money(String label) {
            return new Column(label, Kind.MONEY);
        }

        /// A count column.
        ///
        /// @param label the heading
        /// @return the column
        public static Column count(String label) {
            return new Column(label, Kind.COUNT);
        }
    }
}
