package com.claimflow.history;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/// Database access for the history. Spring Data derived queries only.
public interface ActionHistoryRepository extends JpaRepository<ActionHistory, Long> {

    /// A claim's own history (without its payouts' rows), newest first.
    ///
    /// @param claimId the claim
    /// @return the history rows
    List<ActionHistory> findByClaimIdAndPayoutIdIsNullOrderByActionedOnDescIdDesc(Long claimId);

    /// A payout's history, newest first.
    ///
    /// @param payoutId the payout
    /// @return the history rows
    List<ActionHistory> findByPayoutIdOrderByActionedOnDescIdDesc(Long payoutId);

    /// Every history row of one action in a time range (start included, end excluded), newest first.
    ///
    /// @param action the action, e.g. `REWORK`
    /// @param from   the start of the range
    /// @param to     the end of the range (not included)
    /// @return the history rows
    List<ActionHistory> findByActionAndActionedOnGreaterThanEqualAndActionedOnLessThanOrderByActionedOnDesc(
            HistoryAction action, Instant from, Instant to);

    /// The claim-level history rows (not payout rows) of the given actions on any of the given claims.
    ///
    /// @param claimIds the claims
    /// @param actions  the actions
    /// @return the history rows
    List<ActionHistory> findByClaimIdInAndPayoutIdIsNullAndActionIn(Collection<Long> claimIds,
            Collection<HistoryAction> actions);
}
