package com.claimflow.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/// Sends the workflow emails. The demo has no mail server, so each email is written to the log instead.
///
/// Emails go to ClaimFlow users only (the claims team or the agent), never to the claimant. The log line holds
/// the recipient and the subject only, which name the claim by its reference number, never the claimant.
@Slf4j
@Service
public class EmailService {

    /// The claims team's shared mailbox.
    public static final String CLAIMS_TEAM = "claims-team";

    /// "Sends" an email by logging it.
    ///
    /// @param to      the recipient: a sign-in name or [#CLAIMS_TEAM]
    /// @param subject the subject line
    public void send(String to, String subject) {
        log.info("Email (demo, not sent) to={} subject=\"{}\"", to, subject);
    }
}
