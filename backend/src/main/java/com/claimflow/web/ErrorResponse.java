package com.claimflow.web;

/// The body of every error response: a short, generic message (never a stack trace or internal detail).
///
/// @param message what went wrong, in plain words
public record ErrorResponse(String message) {
}
