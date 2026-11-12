package com.claimflow.config;

import com.claimflow.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/// Application settings under the `app` prefix.
///
/// The demo users (and their passwords) are not in the source: they are supplied at run time from
/// `config/application.yml` next to the build (see `config/application.example.yml`).
///
/// @param demoUsers the sign-in accounts of the demo, one role each
/// @param files     the upload limits
@Validated
@ConfigurationProperties("app")
public record AppProperties(@NotEmpty List<@Valid DemoUser> demoUsers, @Valid @NotNull Files files) {

    /// The upload limits for documents.
    ///
    /// @param maxSize        the largest file accepted
    /// @param maxPerDocument how many files one document may have
    public record Files(@NotNull DataSize maxSize, @Min(1) int maxPerDocument) {
    }

    /// One demo sign-in account.
    ///
    /// @param username    the sign-in name
    /// @param displayName the name shown in the header
    /// @param role        the user's role
    /// @param password    the plain password from the local settings file (encoded with BCrypt at start-up)
    public record DemoUser(
            @NotBlank String username,
            @NotBlank String displayName,
            @NotNull Role role,
            @NotBlank String password) {

        /// Describes the user without the password, so it never ends up in a log.
        ///
        /// @return the user's name and role
        @Override
        public String toString() {
            return "DemoUser[username=" + username + ", role=" + role + "]";
        }
    }
}
