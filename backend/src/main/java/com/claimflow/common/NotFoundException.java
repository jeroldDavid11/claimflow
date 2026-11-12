package com.claimflow.common;

/// The record does not exist, or the user may not see it (both get the same answer, so nobody can probe for other
/// people's records).
public class NotFoundException extends RuntimeException {

    /// Creates the exception.
    ///
    /// @param kind what was asked for, e.g. "Claim"
    /// @param id   the ID asked for
    public NotFoundException(String kind, long id) {
        super(kind + " " + id + " not found or not visible");
    }
}
