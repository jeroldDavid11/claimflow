package com.claimflow.security;

/// The signed-in user as the front end shows it.
///
/// @param username    the sign-in name
/// @param displayName the name shown in the header
/// @param role        the role code, e.g. `CLAIMS_TEAM`
/// @param roleLabel   the role as shown to users, e.g. "Claims team"
public record UserInfo(String username, String displayName, Role role, String roleLabel) {
}
