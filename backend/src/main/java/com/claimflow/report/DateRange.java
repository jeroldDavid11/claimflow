package com.claimflow.report;

import com.claimflow.common.BadRequestException;
import java.time.Instant;
import java.time.LocalDate;

/// A report's date filter as moments in time: from the start of the first Brisbane day to the start of the day
/// after the last one (so both dates are included).
///
/// @param start the first moment included, or `null` for no start
/// @param end   the first moment not included, or `null` for no end
public record DateRange(Instant start, Instant end) {

    /// Builds the range from the filter's dates.
    ///
    /// @param from first date included, or `null`
    /// @param to   last date included, or `null`
    /// @return the range
    /// @throws BadRequestException when both dates are set and `from` is after `to`
    public static DateRange of(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Report dates are the wrong way round");
        }
        return new DateRange(ReportQueries.startOf(from), to == null ? null : ReportQueries.startOf(to.plusDays(1)));
    }
}
