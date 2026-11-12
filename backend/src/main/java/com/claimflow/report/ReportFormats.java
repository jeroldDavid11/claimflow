package com.claimflow.report;

import com.claimflow.config.ClockConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/// How report cells are written: dates as dd/mm/yyyy, times in Brisbane, amounts as plain numbers with two
/// decimals (so a spreadsheet can add them up). Missing values are empty text.
public final class ReportFormats {

    /// Day/month/year.
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /// Day/month/year and 24-hour time, in Brisbane.
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ClockConfig.BRISBANE);

    /// Not instantiated.
    private ReportFormats() {
    }

    /// A date, e.g. "14/08/2026".
    ///
    /// @param date the date, or `null`
    /// @return the date as text, or empty text
    public static String date(LocalDate date) {
        return date == null ? "" : DATE.format(date);
    }

    /// A moment in Brisbane time, e.g. "03/09/2026 00:30".
    ///
    /// @param instant the moment, or `null`
    /// @return the date and time as text, or empty text
    public static String dateTime(Instant instant) {
        return instant == null ? "" : DATE_TIME.format(instant);
    }

    /// An amount, e.g. "4850.00".
    ///
    /// @param amount the amount, or `null`
    /// @return the amount as text, or empty text
    public static String money(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /// Text, with `null` as empty text.
    ///
    /// @param value the text, or `null`
    /// @return the text, or empty text
    public static String text(String value) {
        return value == null ? "" : value;
    }
}
