package com.claimflow.payout;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/// Database access for payouts. Spring Data derived queries or Criteria API specifications only.
public interface PayoutRepository extends JpaRepository<Payout, Long>, JpaSpecificationExecutor<Payout> {

    /// A user's own payouts, except the given statuses, newest change first.
    ///
    /// @param createdBy the owner's sign-in name
    /// @param statuses  statuses to leave out
    /// @return the payouts
    List<Payout> findByCreatedByAndStatusNotInOrderByModifiedOnDesc(String createdBy,
            Collection<PayoutStatus> statuses);

    /// A user's own payouts with one status, newest change first.
    ///
    /// @param createdBy the owner's sign-in name
    /// @param status    the status
    /// @return the payouts
    List<Payout> findByCreatedByAndStatusOrderByModifiedOnDesc(String createdBy, PayoutStatus status);

    /// Everyone's payouts, except the given statuses, newest change first.
    ///
    /// @param statuses statuses to leave out
    /// @return the payouts
    List<Payout> findByStatusNotInOrderByModifiedOnDesc(Collection<PayoutStatus> statuses);

    /// Everyone's payouts with one status, newest change first.
    ///
    /// @param status the status
    /// @return the payouts
    List<Payout> findByStatusOrderByModifiedOnDesc(PayoutStatus status);

    /// A claim's payouts, newest first.
    ///
    /// @param claimId the claim
    /// @return the payouts
    List<Payout> findByClaimIdOrderByCreatedOnDesc(Long claimId);

    /// A claim's payouts with one of the given statuses.
    ///
    /// @param claimId  the claim
    /// @param statuses the statuses
    /// @return the payouts
    List<Payout> findByClaimIdAndStatusIn(Long claimId, Collection<PayoutStatus> statuses);

    /// The payouts with one status on any of the given claims.
    ///
    /// @param claimIds the claims
    /// @param status   the status
    /// @return the payouts
    List<Payout> findByClaimIdInAndStatus(Collection<Long> claimIds, PayoutStatus status);
}
