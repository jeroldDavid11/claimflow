package com.claimflow.claim;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/// Database access for claims. All queries are Spring Data derived queries or Criteria API specifications
/// (parameterised, no string building).
public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {

    /// A user's own claims, except the given statuses, newest change first.
    ///
    /// @param createdBy the owner's sign-in name
    /// @param statuses  statuses to leave out
    /// @return the claims
    List<Claim> findByCreatedByAndStatusNotInOrderByModifiedOnDesc(String createdBy, Collection<ClaimStatus> statuses);

    /// A user's own claims with one status, newest change first.
    ///
    /// @param createdBy the owner's sign-in name
    /// @param status    the status
    /// @return the claims
    List<Claim> findByCreatedByAndStatusOrderByModifiedOnDesc(String createdBy, ClaimStatus status);

    /// Everyone's claims, except the given statuses, newest change first.
    ///
    /// @param statuses statuses to leave out
    /// @return the claims
    List<Claim> findByStatusNotInOrderByModifiedOnDesc(Collection<ClaimStatus> statuses);

    /// Everyone's claims with one status, newest change first.
    ///
    /// @param status the status
    /// @return the claims
    List<Claim> findByStatusOrderByModifiedOnDesc(ClaimStatus status);
}
