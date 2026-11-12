package com.claimflow.claim;

import static com.claimflow.CsrfSupport.withCsrf;
import static com.claimflow.TestFiles.pdf;
import static com.claimflow.TestFiles.upload;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/// Tests the claim form API end to end against the sample data: create, save, submit, decide, delete, and who
/// may do what. Each test runs in a transaction that is rolled back, so the sample data stays as it was.
///
/// Sample data IDs: 3 = CF-000003 (agent1, under review), 6 = CF-000006 (agent1, rework),
/// 8 = CF-000008 (agent1, draft), 11 = CF-000011 (agent1, deleted draft).
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClaimFormApiTest {

    /// A complete Home claim form, ready to submit.
    private static final String COMPLETE_HOME_FORM = """
            {"claimType": "HOME", "policyNumber": "HOM-999001", "claimantName": "Test Claimant",
             "claimantEmail": "test@example.com", "claimantPhone": "0400 123 456", "incidentDate": "2026-11-01",
             "description": "Roof leak after a storm.", "amountClaimed": 1250.50,
             "thirdParties": [{"name": "Pat Witness", "role": "WITNESS"}],
             "declarationAccurate": true, "declarationConsent": true}
            """;

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// An agent starts a draft, submits it too early, completes the form, uploads the documents, submits it, and
    /// the claims team sends it back; the history records each step.
    @Test
    void wholeFlow() throws Exception {
        String created = mockMvc.perform(withCsrf(mockMvc, post("/api/claims")).with(agent1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"claimType\": \"HOME\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refNo", matchesPattern("CF-\\d{6}")))
                .andExpect(jsonPath("$.status", is("DRAFT")))
                .andExpect(jsonPath("$.canEdit", is(true)))
                .andExpect(jsonPath("$.problems", not(empty())))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");

        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/" + id + "/submit")).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message", is("Please fix the items listed.")))
                .andExpect(jsonPath("$.problems[*].field", hasItem("policyNumber")));

        mockMvc.perform(withCsrf(mockMvc, put("/api/claims/" + id)).with(agent1())
                        .contentType(MediaType.APPLICATION_JSON).content(COMPLETE_HOME_FORM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problems[*].field", contains("documentsProvided.CLAIM_FORM",
                        "documentsProvided.PHOTOS", "documentsProvided.REPAIR_QUOTE")))
                .andExpect(jsonPath("$.thirdParties[0].name", is("Pat Witness")));

        for (String document : new String[] {"CLAIM_FORM", "PHOTOS", "REPAIR_QUOTE"}) {
            mockMvc.perform(upload(mockMvc, "/api/claims/" + id + "/files", document, pdf(document + ".pdf"))
                            .with(agent1()))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(get("/api/claims/" + id).with(agent1()))
                .andExpect(jsonPath("$.problems", empty()))
                .andExpect(jsonPath("$.documentsProvided", hasSize(3)));

        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/" + id + "/submit")).with(agent1()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UNDER_REVIEW")))
                .andExpect(jsonPath("$.canEdit", is(false)));

        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/" + id + "/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"REWORK\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].field", is("comments")));

        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/" + id + "/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"REWORK\", \"comments\": \"Add the roofer's invoice.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REWORK")))
                .andExpect(jsonPath("$.canDecide", is(false)));

        mockMvc.perform(get("/api/claims/" + id).with(agent1()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit", is(true)))
                .andExpect(jsonPath("$.history[*].action", contains("REWORK", "SUBMITTED", "FILE_UPLOADED",
                        "FILE_UPLOADED", "FILE_UPLOADED", "SAVED", "CREATED")))
                .andExpect(jsonPath("$.history[0].comments", is("Add the roofer's invoice.")));
    }

    /// A report reader can open a submitted claim with its history and documents, but may not decide.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void reportReaderOpensASubmittedClaim() throws Exception {
        mockMvc.perform(get("/api/claims/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refNo", is("CF-000003")))
                .andExpect(jsonPath("$.canDecide", is(false)))
                .andExpect(jsonPath("$.canEdit", is(false)))
                .andExpect(jsonPath("$.documentsProvided", hasSize(4)))
                .andExpect(jsonPath("$.history[*].action", contains("SUBMITTED", "CREATED")));
    }

    /// Other people's drafts are "not found" for the claims team.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void claimsTeamCannotOpenADraft() throws Exception {
        mockMvc.perform(get("/api/claims/8"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("Not found.")));
    }

    /// Another agent's claim is "not found".
    @Test
    @WithMockUser(username = "agent2", roles = "AGENT")
    void agentCannotOpenAnotherAgentsClaim() throws Exception {
        mockMvc.perform(get("/api/claims/3"))
                .andExpect(status().isNotFound());
    }

    /// The rework sample claim shows the claims team's comment and what is still missing.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void reworkClaimShowsTheCommentAndProblems() throws Exception {
        mockMvc.perform(get("/api/claims/6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit", is(true)))
                .andExpect(jsonPath("$.canDelete", is(false)))
                .andExpect(jsonPath("$.history[0].action", is("REWORK")))
                .andExpect(jsonPath("$.problems[*].field", hasItem("documentsProvided.PHOTOS")));
    }

    /// A report reader cannot start a claim.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void reportReaderCannotCreate() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, post("/api/claims")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    /// The claims team cannot edit a claim.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void claimsTeamCannotSave() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, put("/api/claims/3")).contentType(MediaType.APPLICATION_JSON)
                        .content(COMPLETE_HOME_FORM))
                .andExpect(status().isForbidden());
    }

    /// A claim under review cannot be saved by its owner.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void ownerCannotSaveAClaimUnderReview() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, put("/api/claims/3")).contentType(MediaType.APPLICATION_JSON)
                        .content(COMPLETE_HOME_FORM))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message",
                        is("This cannot be changed in its current status. Please reload it.")));
    }

    /// The owner deletes a draft; it is then gone from view.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void ownerDeletesADraft() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, delete("/api/claims/8")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/claims/8"))
                .andExpect(status().isNotFound());
    }

    /// An already deleted draft cannot be found.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void deletedDraftIsNotFound() throws Exception {
        mockMvc.perform(get("/api/claims/11"))
                .andExpect(status().isNotFound());
    }

    /// Changes without the CSRF token are refused.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void changesNeedTheCsrfToken() throws Exception {
        mockMvc.perform(delete("/api/claims/8"))
                .andExpect(status().isForbidden());
    }

    /// A badly formed email address is a bad request with a generic message.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void badEmailIsABadRequest() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, put("/api/claims/8")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claimantEmail\": \"not an email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("The request is not valid.")));
    }

    /// Unreadable JSON is a bad request, not a server error.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void unreadableJsonIsABadRequest() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, put("/api/claims/8")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claimType\": \"BOAT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("The request is not valid.")));
    }

    /// The form options list the claim types, roles and documents.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void formOptions() throws Exception {
        mockMvc.perform(get("/api/claims/form-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimTypes", hasSize(5)))
                .andExpect(jsonPath("$.claimTypes[0].label", is("Motor")))
                .andExpect(jsonPath("$.thirdPartyRoles", hasSize(3)))
                .andExpect(jsonPath("$.documents", hasSize(RequiredDocument.values().length)));
    }

    /// agent1, as a request post-processor (for tests that switch users).
    ///
    /// @return the post-processor
    private static RequestPostProcessor agent1() {
        return user("agent1").roles("AGENT");
    }

    /// claims1, as a request post-processor (for tests that switch users).
    ///
    /// @return the post-processor
    private static RequestPostProcessor claims1() {
        return user("claims1").roles("CLAIMS_TEAM");
    }
}
