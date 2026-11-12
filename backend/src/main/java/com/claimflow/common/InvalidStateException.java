package com.claimflow.common;

/// The record's status does not allow this change, e.g. saving a claim that is under review.
public class InvalidStateException extends RuntimeException {

    /// Creates the exception.
    ///
    /// @param refNo  the record's reference number
    /// @param status its current status
    /// @param change the change that was tried, e.g. "save"
    public InvalidStateException(String refNo, Enum<?> status, String change) {
        super("Cannot " + change + " " + refNo + " while it is " + status);
    }
}
