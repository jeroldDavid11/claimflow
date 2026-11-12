package com.claimflow.security;

import com.claimflow.config.AppProperties;
import com.claimflow.config.AppProperties.DemoUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/// Sign-in support for the front end: who is signed in, and the CSRF cookie.
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    /// The application settings (the demo users' display names).
    private final AppProperties properties;

    /// Returns the signed-in user. Signed-out callers get 401 from the security filter.
    ///
    /// @param authentication the signed-in user's authentication
    /// @return the user's name and role
    @GetMapping("/me")
    public UserInfo me(Authentication authentication) {
        CurrentUser user = CurrentUser.from(authentication);
        String displayName = properties.demoUsers().stream()
                .filter(demoUser -> demoUser.username().equals(user.username()))
                .map(DemoUser::displayName)
                .findFirst()
                .orElse(user.username());
        return new UserInfo(user.username(), displayName, user.role(), user.role().getLabel());
    }

    /// Sets the `XSRF-TOKEN` cookie, which the front end sends back as the `X-XSRF-TOKEN` header on every
    /// change (sign-in, sign-out, saves).
    ///
    /// @param csrfToken the request's CSRF token (reading it makes Spring Security write the cookie)
    /// @return 204 No Content
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.noContent().build();
    }
}
