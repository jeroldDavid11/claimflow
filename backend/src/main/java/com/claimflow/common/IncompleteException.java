package com.claimflow.common;

import java.util.List;
import lombok.Getter;

/// The record (or decision) is missing something the user must fix; the problems say what and where.
@Getter
public class IncompleteException extends RuntimeException {

    /// What to fix.
    private final transient List<Problem> problems;

    /// Creates the exception.
    ///
    /// @param problems what to fix (not empty)
    public IncompleteException(List<Problem> problems) {
        super(problems.size() + " problem(s) to fix");
        this.problems = List.copyOf(problems);
    }
}
