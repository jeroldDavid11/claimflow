package com.claimflow.claim;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/// Tests the claims API end to end against the sample data in `data.sql`.
///
/// Sample data: 16 claims. agent1 owns 9 (one a deleted draft), agent2 owns 7. 2 are drafts, 1 a deleted draft,
/// 4 are under review.
@SpringBootTest
@AutoConfigureMockMvc
class ClaimApiTest {

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// Signed-out callers get 401, not a login page.
    @Test
    void signedOutIsRefused() throws Exception {
        mockMvc.perform(get("/api/claims"))
                .andExpect(status().isUnauthorized());
    }

    /// An agent sees only their own claims, without deleted drafts.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void agentSeesOwnClaims() throws Exception {
        mockMvc.perform(get("/api/claims"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[*].createdBy", everyItem(is("agent1"))))
                .andExpect(jsonPath("$[0].refNo", is("CF-000008")));
    }

    /// An agent asking for every claim gets 403 and a generic message.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void agentCannotSeeAllClaims() throws Exception {
        mockMvc.perform(get("/api/claims").param("scope", "all"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("You do not have access to this.")));
    }

    /// The claims team sees every claim except the 2 drafts and the deleted draft.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void claimsTeamSeesAllSubmittedClaims() throws Exception {
        mockMvc.perform(get("/api/claims").param("scope", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(13)));
    }

    /// A report reader can filter every claim by status.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void reportReaderFiltersByStatus() throws Exception {
        mockMvc.perform(get("/api/claims").param("scope", "all").param("status", "UNDER_REVIEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[*].statusLabel", everyItem(is("Under review"))));
    }

    /// An unknown scope is a bad request with a generic message.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void unknownScopeIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/claims").param("scope", "everything"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("The request is not valid.")));
    }

    /// An unknown status is a bad request with a generic message.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void unknownStatusIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/claims").param("status", "APPROVED'; DROP TABLE claim;--"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("The request is not valid.")));
    }

    /// Every response carries the security headers.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void responsesCarryTheSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/claims"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Content-Security-Policy"));
    }
}
