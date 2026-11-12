package com.claimflow.history;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/// The kinds of change recorded in the history.
@Getter
@RequiredArgsConstructor
public enum HistoryAction {
    // The agent started a new claim
    CREATED("Created"),
    // The agent saved changes to a draft or a claim sent back for rework
    SAVED("Saved"),
    // The agent submitted the claim for the first time
    SUBMITTED("Submitted"),
    // The agent submitted the claim again after rework
    RESUBMITTED("Resubmitted"),
    // The claims team accepted the claim
    ACCEPTED("Accepted"),
    // The claims team sent the claim back to the agent
    REWORK("Sent back for rework"),
    // The claims team cancelled the claim
    CANCELLED("Cancelled"),
    // The agent deleted the draft
    DRAFT_DELETED("Draft deleted"),
    // The claims team accepted one of a payout's documents (the comment names the document)
    DOCUMENT_ACCEPTED("Document accepted"),
    // The claims team did not accept one of a payout's documents (the comment names the document)
    DOCUMENT_NOT_ACCEPTED("Document not accepted"),
    // The owner uploaded a file (the comment names the document and the file)
    FILE_UPLOADED("File uploaded"),
    // Someone downloaded a file (the comment names the document and the file)
    FILE_DOWNLOADED("File downloaded"),
    // The owner removed a file; it is kept, marked inactive (the comment names the document and the file)
    FILE_REMOVED("File removed");

    /// The action as shown to users.
    private final String label;
}
