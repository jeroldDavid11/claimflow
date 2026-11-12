package com.claimflow.payout;

import com.claimflow.claim.ListScope;
import com.claimflow.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/// Payouts API. Signed-in users only (see the security configuration); the service checks each role's rights.
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PayoutController {

    /// Payout rules.
    private final PayoutService payoutService;

    /// Lists payouts.
    ///
    /// @param authentication the signed-in user
    /// @param scope          `mine` (default) or `all`
    /// @param status         optional status code, e.g. `UNDER_REVIEW`
    /// @return the payouts, newest change first
    @GetMapping("/payouts")
    public List<PayoutSummary> list(
            Authentication authentication,
            @RequestParam(defaultValue = "mine") @Pattern(regexp = "mine|all") String scope,
            @RequestParam(required = false) PayoutStatus status) {
        ListScope listScope = ListScope.valueOf(scope.toUpperCase(Locale.ROOT));
        return payoutService.list(CurrentUser.from(authentication), listScope, status);
    }

    /// The choices the payout form offers (payout types and documents).
    ///
    /// @return the choices
    @GetMapping("/payouts/form-options")
    public PayoutFormOptions formOptions() {
        return PayoutFormOptions.INSTANCE;
    }

    /// Lists the payouts on one claim.
    ///
    /// @param authentication the signed-in user
    /// @param claimId        the claim ID
    /// @return the payouts the user may see, newest first
    @GetMapping("/claims/{claimId:\\d+}/payouts")
    public List<PayoutSummary> listForClaim(Authentication authentication, @PathVariable @Positive long claimId) {
        return payoutService.listForClaim(CurrentUser.from(authentication), claimId);
    }

    /// Starts a new draft payout on the user's own completed claim.
    ///
    /// @param authentication the signed-in user
    /// @param claimId        the claim ID
    /// @param form           what has been filled in so far
    /// @return the new payout, with its reference number
    @PostMapping("/claims/{claimId:\\d+}/payouts")
    @ResponseStatus(HttpStatus.CREATED)
    public PayoutDetail create(Authentication authentication, @PathVariable @Positive long claimId,
            @Valid @RequestBody PayoutForm form) {
        return payoutService.create(CurrentUser.from(authentication), claimId, form);
    }

    /// Returns one payout.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    /// @return the payout
    @GetMapping("/payouts/{id:\\d+}")
    public PayoutDetail get(Authentication authentication, @PathVariable @Positive long id) {
        return payoutService.get(CurrentUser.from(authentication), id);
    }

    /// Saves the owner's draft or rework payout.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    /// @param form           the form
    /// @return the saved payout
    @PutMapping("/payouts/{id:\\d+}")
    public PayoutDetail save(Authentication authentication, @PathVariable @Positive long id,
            @Valid @RequestBody PayoutForm form) {
        return payoutService.save(CurrentUser.from(authentication), id, form);
    }

    /// Submits the owner's payout for review.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    /// @return the submitted payout
    @PostMapping("/payouts/{id:\\d+}/submit")
    public PayoutDetail submit(Authentication authentication, @PathVariable @Positive long id) {
        return payoutService.submit(CurrentUser.from(authentication), id);
    }

    /// Records the claims team's decision on one document.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    /// @param documentType   the document
    /// @param request        accepted or not accepted
    /// @return the payout after the decision
    @PostMapping("/payouts/{id:\\d+}/documents/{documentType}/decision")
    public PayoutDetail decideDocument(Authentication authentication, @PathVariable @Positive long id,
            @PathVariable PayoutDocType documentType, @Valid @RequestBody DocumentDecisionRequest request) {
        return payoutService.decideDocument(CurrentUser.from(authentication), id, documentType, request.decision());
    }

    /// Records the claims team's decision on the payout.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    /// @param request        the decision and comment
    /// @return the payout after the decision
    @PostMapping("/payouts/{id:\\d+}/decision")
    public PayoutDetail decide(Authentication authentication, @PathVariable @Positive long id,
            @Valid @RequestBody PayoutDecisionRequest request) {
        return payoutService.decide(CurrentUser.from(authentication), id, request);
    }

    /// Deletes the owner's draft payout.
    ///
    /// @param authentication the signed-in user
    /// @param id             the payout ID
    @DeleteMapping("/payouts/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @PathVariable @Positive long id) {
        payoutService.delete(CurrentUser.from(authentication), id);
    }
}
