package com.claimflow.claim;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/// The claim form as the agent saves it (steps 1, 2, 3 and 5). Every field may be empty on a draft.
///
/// Documents (step 4) are not part of the form: a document is provided once a file is uploaded for it.
///
/// The constraints here are hard limits checked on every save; whether the claim is complete enough to submit is
/// checked by [ClaimValidator].
///
/// @param claimType          kind of insurance
/// @param policyNumber       the policy claimed on (letters, digits and dashes)
/// @param claimantName       the policy holder
/// @param claimantEmail      the claimant's email address
/// @param claimantPhone      the claimant's phone number
/// @param incidentDate       when the loss happened
/// @param description        what happened
/// @param amountClaimed      amount claimed, in dollars
/// @param policeReportNumber the police report number
/// @param thirdParties       people involved (up to 20)
/// @param declarationAccurate the agent declares the information is true and complete (missing = no)
/// @param declarationConsent  the agent declares the claimant agreed to the claim (missing = no)
public record ClaimForm(
        ClaimType claimType,
        @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9-]*") String policyNumber,
        @Size(max = 100) String claimantName,
        @Size(max = 200) @Email String claimantEmail,
        @Size(max = 30) @Pattern(regexp = "[0-9 +()-]*") String claimantPhone,
        LocalDate incidentDate,
        @Size(max = 2000) String description,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amountClaimed,
        @Size(max = 30) String policeReportNumber,
        @Size(max = 20) List<@Valid @NotNull ThirdParty> thirdParties,
        Boolean declarationAccurate,
        Boolean declarationConsent) {
}
