package com.claimflow.claim;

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

/// Claims API. Signed-in users only (see the security configuration); the service checks each role's rights.
@RestController
@RequestMapping("/api/claims")
@RequiredArgsConstructor
public class ClaimController {

    /// Claim rules.
    private final ClaimService claimService;

    /// Lists claims.
    ///
    /// @param authentication the signed-in user
    /// @param scope          `mine` (default) or `all`
    /// @param status         optional status code, e.g. `UNDER_REVIEW`
    /// @return the claims, newest change first
    @GetMapping
    public List<ClaimSummary> list(
            Authentication authentication,
            @RequestParam(defaultValue = "mine") @Pattern(regexp = "mine|all") String scope,
            @RequestParam(required = false) ClaimStatus status) {
        ListScope listScope = ListScope.valueOf(scope.toUpperCase(Locale.ROOT));
        return claimService.list(CurrentUser.from(authentication), listScope, status);
    }

    /// The choices the claim form offers (claim types, third-party roles, required documents).
    ///
    /// @return the choices
    @GetMapping("/form-options")
    public FormOptions formOptions() {
        return FormOptions.INSTANCE;
    }

    /// Returns one claim.
    ///
    /// @param authentication the signed-in user
    /// @param id             the claim ID
    /// @return the claim
    @GetMapping("/{id:\\d+}")
    public ClaimDetail get(Authentication authentication, @PathVariable @Positive long id) {
        return claimService.get(CurrentUser.from(authentication), id);
    }

    /// Starts a new draft claim (agents only).
    ///
    /// @param authentication the signed-in user
    /// @param form           what has been filled in so far
    /// @return the new claim, with its reference number
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClaimDetail create(Authentication authentication, @Valid @RequestBody ClaimForm form) {
        return claimService.create(CurrentUser.from(authentication), form);
    }

    /// Saves the owner's draft or rework claim.
    ///
    /// @param authentication the signed-in user
    /// @param id             the claim ID
    /// @param form           the form
    /// @return the saved claim
    @PutMapping("/{id:\\d+}")
    public ClaimDetail save(Authentication authentication, @PathVariable @Positive long id,
            @Valid @RequestBody ClaimForm form) {
        return claimService.save(CurrentUser.from(authentication), id, form);
    }

    /// Submits the owner's claim for review.
    ///
    /// @param authentication the signed-in user
    /// @param id             the claim ID
    /// @return the submitted claim
    @PostMapping("/{id:\\d+}/submit")
    public ClaimDetail submit(Authentication authentication, @PathVariable @Positive long id) {
        return claimService.submit(CurrentUser.from(authentication), id);
    }

    /// Records the claims team's decision.
    ///
    /// @param authentication the signed-in user
    /// @param id             the claim ID
    /// @param request        the decision and comment
    /// @return the claim after the decision
    @PostMapping("/{id:\\d+}/decision")
    public ClaimDetail decide(Authentication authentication, @PathVariable @Positive long id,
            @Valid @RequestBody DecisionRequest request) {
        return claimService.decide(CurrentUser.from(authentication), id, request);
    }

    /// Deletes the owner's draft.
    ///
    /// @param authentication the signed-in user
    /// @param id             the claim ID
    @DeleteMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @PathVariable @Positive long id) {
        claimService.delete(CurrentUser.from(authentication), id);
    }
}
