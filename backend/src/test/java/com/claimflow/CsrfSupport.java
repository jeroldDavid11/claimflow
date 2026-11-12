package com.claimflow;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/// The CSRF steps of the React front end, for API tests: read the `XSRF-TOKEN` cookie from `/api/csrf`, then
/// send it back as the `X-XSRF-TOKEN` header.
///
/// Spring Security's `csrf()` test helper is not used: it swaps the cookie store for a session store in the
/// shared test context, which breaks other tests.
public final class CsrfSupport {

    /// Not instantiated.
    private CsrfSupport() {
    }

    /// Adds the CSRF cookie and the matching header to a request.
    ///
    /// @param mockMvc the web layer
    /// @param request the request (a plain or a multipart request)
    /// @param <B>     the request builder type
    /// @return the request with the cookie and header
    /// @throws Exception when the CSRF call fails
    public static <B extends AbstractMockHttpServletRequestBuilder<B>> B withCsrf(MockMvc mockMvc, B request)
            throws Exception {
        Cookie cookie = csrfCookie(mockMvc);
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }

    /// Calls `/api/csrf` and returns the `XSRF-TOKEN` cookie it sets (the test fails when there is none).
    ///
    /// @param mockMvc the web layer
    /// @return the cookie
    /// @throws Exception when the call fails
    public static Cookie csrfCookie(MockMvc mockMvc) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/csrf"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        return cookie;
    }
}
