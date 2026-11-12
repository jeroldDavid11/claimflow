package com.claimflow.security;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.claimflow.CsrfSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/// Tests sign-in, sign-out, the signed-in user and the CSRF cookie, with the test demo users.
///
/// Changes go through the same CSRF steps as the React front end (see [CsrfSupport]).
@SpringBootTest
@AutoConfigureMockMvc
class SignInApiTest {

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// The right password signs in (204, no redirect).
    @Test
    void signInWithTheRightPassword() throws Exception {
        mockMvc.perform(withCsrf(post("/api/login")).param("username", "agent1").param("password", "test-agent1"))
                .andExpect(status().isNoContent());
    }

    /// A wrong password gets 401.
    @Test
    void signInWithAWrongPassword() throws Exception {
        mockMvc.perform(withCsrf(post("/api/login")).param("username", "agent1").param("password", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    /// An unknown user gets 401, the same as a wrong password.
    @Test
    void signInAsAnUnknownUser() throws Exception {
        mockMvc.perform(withCsrf(post("/api/login")).param("username", "nobody").param("password", "test-agent1"))
                .andExpect(status().isUnauthorized());
    }

    /// Sign-in without the CSRF token is refused.
    @Test
    void signInWithoutCsrfIsRefused() throws Exception {
        mockMvc.perform(post("/api/login").param("username", "agent1").param("password", "test-agent1"))
                .andExpect(status().isForbidden());
    }

    /// The cookie alone is not enough: the header must carry the same token.
    @Test
    void signInWithAWrongCsrfHeaderIsRefused() throws Exception {
        mockMvc.perform(post("/api/login").cookie(CsrfSupport.csrfCookie(mockMvc))
                        .header("X-XSRF-TOKEN", "not-the-token")
                        .param("username", "agent1").param("password", "test-agent1"))
                .andExpect(status().isForbidden());
    }

    /// The signed-in user comes back with their display name and role.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void meReturnsTheUser() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("claims1")))
                .andExpect(jsonPath("$.displayName", is("Alex Morgan")))
                .andExpect(jsonPath("$.role", is("CLAIMS_TEAM")))
                .andExpect(jsonPath("$.roleLabel", is("Claims team")));
    }

    /// A user missing from the settings falls back to their sign-in name.
    @Test
    @WithMockUser(username = "visitor", roles = "REPORT_READER")
    void meFallsBackToTheUsername() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(jsonPath("$.displayName", is("visitor")));
    }

    /// Signed-out callers get 401 from the signed-in user address.
    @Test
    void meWhenSignedOut() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized());
    }

    /// Sign-out answers 204.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void signOut() throws Exception {
        mockMvc.perform(withCsrf(post("/api/logout")))
                .andExpect(status().isNoContent());
    }

    /// Health is public; other actuator endpoints are not.
    @Test
    void onlyHealthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized());
    }

    /// Adds the CSRF cookie and header to a request, as the front end does.
    ///
    /// @param request the request
    /// @return the request with the cookie and the matching header
    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        return CsrfSupport.withCsrf(mockMvc, request);
    }
}
