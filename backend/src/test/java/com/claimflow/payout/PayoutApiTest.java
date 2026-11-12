package com.claimflow.payout;

import static com.claimflow.CsrfSupport.withCsrf;
import static com.claimflow.TestFiles.pdf;
import static com.claimflow.TestFiles.upload;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/// Tests the payouts API end to end against the sample data. Each test runs in a transaction that is rolled back.
///
/// Sample data: claims 1 (CF-000001, agent1, $4,850, completed), 3 (CF-000003, agent1, under review) and 14
/// (CF-000014, agent1, $2,350, completed). Payouts 1 to 6: PO-000001 accepted and PO-000002 under review on
/// CF-000001 ($4,200 + $450), PO-000003 rework (agent2), PO-000004 under review (agent2), PO-000005 a draft
/// (agent1), PO-000006 cancelled (agent2).
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PayoutApiTest {

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// The owner requests a payout, uploads its documents and submits it; the claims team decides on each
    /// document, cannot accept until both are accepted, then accepts. The history records it all.
    @Test
    void wholeFlow() throws Exception {
        String created = mockMvc.perform(withCsrf(mockMvc, post("/api/claims/14/payouts")).with(agent1())
                        .contentType(MediaType.APPLICATION_JSON).content(repairerForm("2350.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refNo", matchesPattern("PO-\\d{6}")))
                .andExpect(jsonPath("$.claimRefNo", is("CF-000014")))
                .andExpect(jsonPath("$.bsb", is("064-000")))
                .andExpect(jsonPath("$.problems[*].field", contains("documents.INVOICE", "documents.BANK_DETAILS")))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");
        String payout = "/api/payouts/" + id;
        for (String document : new String[] {"INVOICE", "BANK_DETAILS"}) {
            mockMvc.perform(upload(mockMvc, payout + "/files", document, pdf(document + ".pdf")).with(agent1()))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(withCsrf(mockMvc, post(payout + "/submit")).with(agent1()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UNDER_REVIEW")));

        mockMvc.perform(withCsrf(mockMvc, post(payout + "/documents/INVOICE/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"ACCEPTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[0].decisionLabel", is("Accepted")));

        mockMvc.perform(withCsrf(mockMvc, post(payout + "/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"ACCEPT\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].field", is("documents.BANK_DETAILS")));

        mockMvc.perform(withCsrf(mockMvc, post(payout + "/documents/BANK_DETAILS/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"ACCEPTED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(withCsrf(mockMvc, post(payout + "/decision")).with(claims1())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\": \"ACCEPT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        mockMvc.perform(get(payout).with(agent1()))
                .andExpect(jsonPath("$.history[*].action", contains("ACCEPTED", "DOCUMENT_ACCEPTED",
                        "DOCUMENT_ACCEPTED", "SUBMITTED", "FILE_UPLOADED", "FILE_UPLOADED", "CREATED")));
        // The claim's own history does not show the payout's rows
        mockMvc.perform(get("/api/claims/14").with(agent1()))
                .andExpect(jsonPath("$.history[*].action", contains("ACCEPTED", "SUBMITTED", "CREATED")));
    }

    /// A payout bigger than what is left on the claim ($4,850 - $4,200 - $450 = $200) is not submitted.
    @Test
    void amountOverWhatIsLeftIsRefused() throws Exception {
        String created = mockMvc.perform(withCsrf(mockMvc, post("/api/claims/1/payouts")).with(agent1())
                        .contentType(MediaType.APPLICATION_JSON).content(repairerForm("200.01")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remaining", is(200.0)))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");

        mockMvc.perform(withCsrf(mockMvc, post("/api/payouts/" + id + "/submit")).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message",
                        is("The amount is more than the $200.00 left on the claim.")));
    }

    /// Payouts are only requested on completed claims.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void payoutOnAClaimUnderReviewIsRefused() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/3/payouts")).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    /// Another agent's claim is not found.
    @Test
    @WithMockUser(username = "agent2", roles = "AGENT")
    void payoutOnAnotherAgentsClaimIsNotFound() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/1/payouts")).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    /// The claims team sees every payout except the draft.
    @Test
    @WithMockUser(username = "claims1", roles = "CLAIMS_TEAM")
    void claimsTeamListsSubmittedPayouts() throws Exception {
        mockMvc.perform(get("/api/payouts").param("scope", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].refNo", hasItem("PO-000003")));
    }

    /// An agent sees their own payouts, drafts included.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void agentListsOwnPayouts() throws Exception {
        mockMvc.perform(get("/api/payouts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].createdBy", everyItem(is("agent1"))));
    }

    /// An agent may not list everyone's payouts.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void agentCannotListAllPayouts() throws Exception {
        mockMvc.perform(get("/api/payouts").param("scope", "all"))
                .andExpect(status().isForbidden());
    }

    /// A report reader sees a claim's two submitted payouts, cannot open a draft, and cannot decide.
    @Test
    @WithMockUser(username = "reader1", roles = "REPORT_READER")
    void reportReaderLooksOnly() throws Exception {
        mockMvc.perform(get("/api/claims/1/payouts"))
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/api/payouts/5"))
                .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(mockMvc, post("/api/payouts/2/decision")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"CANCEL\", \"comments\": \"No\"}"))
                .andExpect(status().isForbidden());
    }

    /// The rework sample shows the rejected document and the rework count to its owner.
    @Test
    @WithMockUser(username = "agent2", roles = "AGENT")
    void reworkSampleShowsTheRejectedDocument() throws Exception {
        mockMvc.perform(get("/api/payouts/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit", is(true)))
                .andExpect(jsonPath("$.reworkCount", is(1)))
                .andExpect(jsonPath("$.documents[1].decision", is("NOT_ACCEPTED")))
                .andExpect(jsonPath("$.history[0].comments",
                        is("The bank details are not on the roofer's letterhead.")));
    }

    /// The owner deletes the draft sample; a submitted payout cannot be deleted.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void ownerDeletesOnlyDrafts() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, delete("/api/payouts/5")))
                .andExpect(status().isNoContent());
        mockMvc.perform(withCsrf(mockMvc, delete("/api/payouts/2")))
                .andExpect(status().isConflict());
    }

    /// A badly formed BSB is a bad request.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void badBsbIsABadRequest() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/14/payouts")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bsb\": \"12-34\"}"))
                .andExpect(status().isBadRequest());
    }

    /// A completed claim tells its owner a payout can be requested; others are not told so.
    @Test
    void claimSaysWhetherAPayoutCanBeRequested() throws Exception {
        mockMvc.perform(get("/api/claims/14").with(agent1()))
                .andExpect(jsonPath("$.canRequestPayout", is(true)));
        mockMvc.perform(get("/api/claims/3").with(agent1()))
                .andExpect(jsonPath("$.canRequestPayout", is(false)));
        mockMvc.perform(get("/api/claims/14").with(claims1()))
                .andExpect(jsonPath("$.canRequestPayout", is(false)));
    }

    /// The form options list the payout types and documents.
    @Test
    @WithMockUser(username = "agent1", roles = "AGENT")
    void formOptions() throws Exception {
        mockMvc.perform(get("/api/payouts/form-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payoutTypes", hasSize(3)))
                .andExpect(jsonPath("$.documents", hasSize(4)));
    }

    /// A complete repairer payout form with a due date a month away.
    ///
    /// @param amount the amount
    /// @return the JSON body
    private static String repairerForm(String amount) {
        LocalDate due = LocalDate.now(ZoneId.of("Australia/Brisbane")).plusMonths(1);
        return """
                {"payoutType": "REPAIRER", "payeeName": "Smash Repairs", "reference": "INV-1", "amount": %s,
                 "dueDate": "%s", "bsb": "064000", "accountNumber": "12345678",
                 "declarationPayeeChecked": true}
                """.formatted(amount, due);
    }

    /// agent1, as a request post-processor.
    ///
    /// @return the post-processor
    private static RequestPostProcessor agent1() {
        return user("agent1").roles("AGENT");
    }

    /// claims1, as a request post-processor.
    ///
    /// @return the post-processor
    private static RequestPostProcessor claims1() {
        return user("claims1").roles("CLAIMS_TEAM");
    }
}
