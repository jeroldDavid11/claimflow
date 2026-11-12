package com.claimflow.history;

import java.time.Instant;

/// One row of a claim's history list.
///
/// @param action      the action code, e.g. `REWORK`
/// @param actionLabel the action as shown, e.g. "Sent back for rework"
/// @param comments    the comment given, or `null`
/// @param actionedBy  sign-in name of the user who made the change
/// @param actionedOn  when the change was made
public record HistoryEntry(
        HistoryAction action,
        String actionLabel,
        String comments,
        String actionedBy,
        Instant actionedOn) {

    /// Builds the list row for a history record.
    ///
    /// @param history the history record
    /// @return the list row
    public static HistoryEntry from(ActionHistory history) {
        return new HistoryEntry(history.getAction(), history.getAction().getLabel(), history.getComments(),
                history.getActionedBy(), history.getActionedOn());
    }
}
