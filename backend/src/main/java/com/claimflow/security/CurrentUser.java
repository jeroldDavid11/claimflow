package com.claimflow.security;

import java.util.Arrays;
import java.util.Objects;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/// The signed-in user, as the services need it: the sign-in name and the role.
///
/// @param username the sign-in name
/// @param role     the user's role
public record CurrentUser(String username, Role role) {

    /// Spring Security's prefix on role authorities.
    private static final String ROLE_PREFIX = "ROLE_";

    /// Reads the user from Spring Security's authentication.
    ///
    /// @param authentication the signed-in user's authentication
    /// @return the current user
    /// @throws InsufficientAuthenticationException when the user has no ClaimFlow role
    public static CurrentUser from(Authentication authentication) {
        Role role = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(Objects::nonNull)
                .map(CurrentUser::toRole)
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow(() -> new InsufficientAuthenticationException("No ClaimFlow role"));
        return new CurrentUser(authentication.getName(), role);
    }

    /// Converts a role authority to a role.
    ///
    /// @param authority the authority, e.g. `ROLE_AGENT`
    /// @return the role, or `null` when the authority is not a ClaimFlow role
    static Role toRole(String authority) {
        return Arrays.stream(Role.values())
                .filter(role -> (ROLE_PREFIX + role.name()).equals(authority))
                .findFirst()
                .orElse(null);
    }
}
