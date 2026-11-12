package com.claimflow.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/// The application clock. The business works in Brisbane time, so "today" (e.g. for incident dates) is
/// Brisbane's date.
@Configuration
public class ClockConfig {

    /// The business time zone.
    public static final ZoneId BRISBANE = ZoneId.of("Australia/Brisbane");

    /// The clock in Brisbane time.
    ///
    /// @return the clock
    @Bean
    Clock clock() {
        return Clock.system(BRISBANE);
    }
}
