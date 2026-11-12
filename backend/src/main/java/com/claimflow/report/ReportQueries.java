package com.claimflow.report;

import com.claimflow.claim.Claim;
import com.claimflow.claim.ClaimRepository;
import com.claimflow.claim.ClaimStatus;
import com.claimflow.claim.ClaimType;
import com.claimflow.config.ClockConfig;
import com.claimflow.payout.Payout;
import com.claimflow.payout.PayoutRepository;
import com.claimflow.payout.PayoutStatus;
import com.claimflow.payout.PayoutType;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/// The report queries shared by the reports and the dashboard: submitted claims and payouts with optional
/// filters, as Criteria API specifications (parameterised, no string building).
@Component
@RequiredArgsConstructor
public class ReportQueries {

    /// Newest submission first.
    private static final Sort BY_SUBMITTED = Sort.by(Sort.Direction.DESC, "submittedOn");

    /// Claim database access.
    private final ClaimRepository claimRepository;

    /// Payout database access.
    private final PayoutRepository payoutRepository;

    /// Claims matching the filters, newest submission first.
    ///
    /// @param start     start of the submitted range, or `null`
    /// @param end       end of the submitted range (not included), or `null`
    /// @param statuses  the statuses to include
    /// @param claimType only this type, or `null`
    /// @return the claims
    public List<Claim> findClaims(Instant start, Instant end, Collection<ClaimStatus> statuses,
            ClaimType claimType) {
        Specification<Claim> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("status").in(statuses));
            if (claimType != null) {
                predicates.add(cb.equal(root.get("claimType"), claimType));
            }
            if (start != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("submittedOn"), start));
            }
            if (end != null) {
                predicates.add(cb.lessThan(root.<Instant>get("submittedOn"), end));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return claimRepository.findAll(spec, BY_SUBMITTED);
    }

    /// Payouts matching the filters, newest submission first.
    ///
    /// @param start      start of the submitted range, or `null`
    /// @param end        end of the submitted range (not included), or `null`
    /// @param statuses   the statuses to include
    /// @param payoutType only this type, or `null`
    /// @return the payouts
    public List<Payout> findPayouts(Instant start, Instant end, Collection<PayoutStatus> statuses,
            PayoutType payoutType) {
        Specification<Payout> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("status").in(statuses));
            if (payoutType != null) {
                predicates.add(cb.equal(root.get("payoutType"), payoutType));
            }
            if (start != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("submittedOn"), start));
            }
            if (end != null) {
                predicates.add(cb.lessThan(root.<Instant>get("submittedOn"), end));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return payoutRepository.findAll(spec, BY_SUBMITTED);
    }

    /// The first moment of a Brisbane date.
    ///
    /// @param date the date, or `null`
    /// @return midnight at the start of that day in Brisbane, or `null`
    public static Instant startOf(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ClockConfig.BRISBANE).toInstant();
    }
}
