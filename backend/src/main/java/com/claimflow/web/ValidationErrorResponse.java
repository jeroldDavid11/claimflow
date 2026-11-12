package com.claimflow.web;

import com.claimflow.common.Problem;
import java.util.List;

/// The body of a 422 response: a short message plus what to fix, step by step. The problems are written for the
/// user (e.g. "Enter the policy number.") and hold no internal detail.
///
/// @param message  what went wrong, in plain words
/// @param problems what to fix
public record ValidationErrorResponse(String message, List<Problem> problems) {
}
