package com.claimflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/// Entry point of the ClaimFlow back end: a REST API for lodging, reviewing and paying insurance claims.
@SpringBootApplication
@ConfigurationPropertiesScan
public class ClaimflowApplication {

    /// Starts the application.
    ///
    /// @param args command-line arguments
    public static void main(String[] args) {
        SpringApplication.run(ClaimflowApplication.class, args);
    }
}
