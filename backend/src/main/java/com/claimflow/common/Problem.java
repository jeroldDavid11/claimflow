package com.claimflow.common;

/// Something that stops a record (claim or payout) moving on, tied to a step and field of its form.
///
/// @param step    the form step
/// @param field   the form field, e.g. `policyNumber`
/// @param message what to fix, in plain words
public record Problem(int step, String field, String message) {
}
