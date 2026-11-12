package com.claimflow.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.TestingAuthenticationToken;

/// Tests for [CurrentUser].
class CurrentUserTest {

    /// The role is read from the `ROLE_` authority.
    @Test
    void fromReadsTheRole() {
        CurrentUser user = CurrentUser.from(new TestingAuthenticationToken("claims1", "x", "ROLE_CLAIMS_TEAM"));

        assertEquals(new CurrentUser("claims1", Role.CLAIMS_TEAM), user);
    }

    /// Other authorities are skipped; the first ClaimFlow role wins.
    @Test
    void fromSkipsAuthoritiesThatAreNotClaimFlowRoles() {
        CurrentUser user = CurrentUser.from(
                new TestingAuthenticationToken("agent1", "x", "SCOPE_read", "ROLE_ADMIN", "ROLE_AGENT"));

        assertEquals(Role.AGENT, user.role());
    }

    /// A user without a ClaimFlow role is refused.
    @Test
    void fromRefusesAUserWithoutARole() {
        TestingAuthenticationToken authentication = new TestingAuthenticationToken("someone", "x", "ROLE_ADMIN");

        assertThrows(InsufficientAuthenticationException.class, () -> CurrentUser.from(authentication));
    }

    /// The role name must match exactly, with the prefix.
    @Test
    void toRoleNeedsThePrefixAndTheExactName() {
        assertEquals(Role.REPORT_READER, CurrentUser.toRole("ROLE_REPORT_READER"));
        assertNull(CurrentUser.toRole("REPORT_READER"));
        assertNull(CurrentUser.toRole("ROLE_agent"));
        assertNull(CurrentUser.toRole(null));
    }
}
