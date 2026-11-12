package com.claimflow.report;

import java.time.LocalDate;

/// The filters a report was run with. Every filter is optional.
///
/// @param from   first date included (Brisbane), or `null` for no start
/// @param to     last date included (Brisbane), or `null` for no end
/// @param status a status code the report offers, or `null` for all
/// @param type   a type code the report offers, or `null` for all
public record ReportFilter(LocalDate from, LocalDate to, String status, String type) {

    /// Describes the filters for the export log, e.g. `from=2026-10-01;status=REWORK`.
    ///
    /// @return the filters that were set, or `none`
    public String describe() {
        StringBuilder text = new StringBuilder();
        append(text, "from", from);
        append(text, "to", to);
        append(text, "status", status);
        append(text, "type", type);
        return text.isEmpty() ? "none" : text.toString();
    }

    /// Adds one filter to the description when it is set.
    ///
    /// @param text  the description so far
    /// @param name  the filter's name
    /// @param value its value, or `null`
    private static void append(StringBuilder text, String name, Object value) {
        if (value == null) {
            return;
        }
        if (!text.isEmpty()) {
            text.append(';');
        }
        text.append(name).append('=').append(value);
    }
}
