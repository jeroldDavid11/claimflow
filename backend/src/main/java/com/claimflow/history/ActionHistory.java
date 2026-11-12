package com.claimflow.history;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/// One change to a claim or payout: who did what, when, and why. A row is written for every change.
///
/// A JPA entity, so getters and setters rather than `@Data` (see `Claim`).
@Entity
@Table(name = "action_history")
@Getter
@Setter
@NoArgsConstructor
public class ActionHistory {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// The claim that changed.
    @Column(nullable = false)
    private Long claimId;

    /// The payout that changed, or `null` for a change to the claim itself (payouts come in part 3).
    private Long payoutId;

    /// What was done.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private HistoryAction action;

    /// The comment given with the change, if any.
    @Column(length = 1000)
    private String comments;

    /// Sign-in name of the user who made the change.
    @Column(nullable = false, length = 50)
    private String actionedBy;

    /// When the change was made.
    @Column(nullable = false)
    private Instant actionedOn;
}
