package com.claimflow.common;

/// The request asks for something that makes no sense, e.g. a report filter with an unknown status or a date
/// range that ends before it starts. Answered with a generic 400.
public class BadRequestException extends RuntimeException {

    /// Creates the exception.
    ///
    /// @param message what was wrong (logged only, never sent to the caller)
    public BadRequestException(String message) {
        super(message);
    }
}
