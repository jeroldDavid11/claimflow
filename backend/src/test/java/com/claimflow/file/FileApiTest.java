package com.claimflow.file;

import static com.claimflow.CsrfSupport.withCsrf;
import static com.claimflow.TestFiles.pdf;
import static com.claimflow.TestFiles.upload;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.claimflow.TestFiles;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/// Tests document uploads end to end against the sample data, especially the owner-only rules. Each test runs
/// in a transaction that is rolled back.
///
/// Sample data: claim 6 = CF-000006 (agent1, Home, rework; only the claim form has a file, photos and repair
/// quote are missing), claim 3 = CF-000003 (agent1, under review, 4 files), claim 9 = CF-000009 (agent2, draft).
/// Payout 3 = PO-000003 (agent2, rework; bank details not accepted).
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FileApiTest {

    /// The web layer, called without a real server.
    @Autowired
    private MockMvc mockMvc;

    /// The owner uploads the missing documents of a rework claim; the document then counts as provided, the file
    /// lists and downloads byte for byte, and the history records upload and download.
    @Test
    void ownerUploadsListsAndDownloads() throws Exception {
        mockMvc.perform(get("/api/claims/6").with(agent1()))
                .andExpect(jsonPath("$.problems[*].field", hasItem("documentsProvided.PHOTOS")));

        String body = mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS", pdf("kitchen photos.pdf"))
                        .with(agent1()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName", is("kitchen photos.pdf")))
                .andExpect(jsonPath("$.contentType", is("application/pdf")))
                .andExpect(jsonPath("$.canRemove", is(true)))
                .andReturn().getResponse().getContentAsString();
        int fileId = JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/claims/6").with(agent1()))
                .andExpect(jsonPath("$.documentsProvided", hasItem("PHOTOS")))
                .andExpect(jsonPath("$.problems[*].field", not(hasItem("documentsProvided.PHOTOS"))));
        mockMvc.perform(get("/api/claims/6/files").with(agent1()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].documentType", is("PHOTOS")));

        byte[] downloaded = mockMvc.perform(get("/api/files/" + fileId).with(claims1()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("kitchen photos.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(TestFiles.PDF, downloaded);

        mockMvc.perform(get("/api/claims/6").with(agent1()))
                .andExpect(jsonPath("$.history[0].action", is("FILE_DOWNLOADED")))
                .andExpect(jsonPath("$.history[0].actionedBy", is("claims1")))
                .andExpect(jsonPath("$.history[1].action", is("FILE_UPLOADED")))
                .andExpect(jsonPath("$.history[1].comments", is("Photos of the damage: kitchen photos.pdf")));
    }

    /// Removing the only file of a document makes it missing again; the removed file can no longer be downloaded.
    @Test
    void ownerRemovesAFile() throws Exception {
        String body = mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "REPAIR_QUOTE", pdf("quote.pdf"))
                        .with(agent1()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int fileId = JsonPath.read(body, "$.id");

        mockMvc.perform(withCsrf(mockMvc, delete("/api/files/" + fileId)).with(agent1()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/claims/6").with(agent1()))
                .andExpect(jsonPath("$.documentsProvided", not(hasItem("REPAIR_QUOTE"))))
                .andExpect(jsonPath("$.history[0].action", is("FILE_REMOVED")));
        mockMvc.perform(get("/api/files/" + fileId).with(agent1()))
                .andExpect(status().isNotFound());
    }

    /// The claims team and report readers can see a claim's files and download them, but not upload or remove.
    @Test
    void othersOnlyDownload() throws Exception {
        String files = mockMvc.perform(get("/api/claims/3/files").with(reader1()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].canRemove", is(false)))
                .andReturn().getResponse().getContentAsString();
        int fileId = JsonPath.read(files, "$[0].id");

        mockMvc.perform(get("/api/files/" + fileId).with(reader1()))
                .andExpect(status().isOk());
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS", pdf("x.pdf")).with(claims1()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, delete("/api/files/" + fileId)).with(claims1()))
                .andExpect(status().isForbidden());
    }

    /// Another agent cannot see, download or upload to someone else's claim; drafts are hidden from the team.
    @Test
    void otherPeopleCannotFindTheFiles() throws Exception {
        String files = mockMvc.perform(get("/api/claims/3/files").with(agent1()))
                .andReturn().getResponse().getContentAsString();
        int fileId = JsonPath.read(files, "$[0].id");

        mockMvc.perform(get("/api/claims/3/files").with(agent2())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/files/" + fileId).with(agent2())).andExpect(status().isNotFound());
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS", pdf("x.pdf")).with(agent2()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/claims/9/files").with(claims1())).andExpect(status().isNotFound());
    }

    /// Files of a claim under review are locked, even for its owner.
    @Test
    void filesAreLockedUnderReview() throws Exception {
        String files = mockMvc.perform(get("/api/claims/3/files").with(agent1()))
                .andExpect(jsonPath("$[0].canRemove", is(false)))
                .andReturn().getResponse().getContentAsString();
        int fileId = JsonPath.read(files, "$[0].id");

        mockMvc.perform(upload(mockMvc, "/api/claims/3/files", "PHOTOS", pdf("x.pdf")).with(agent1()))
                .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(mockMvc, delete("/api/files/" + fileId)).with(agent1()))
                .andExpect(status().isConflict());
    }

    /// Refused files get a 422 with a message for the user: a program renamed .pdf, a mismatched ending, an empty
    /// file, and a document the claim type does not need.
    @Test
    void badFilesAreRefusedWithAMessage() throws Exception {
        MockMultipartFile program = new MockMultipartFile("file", "invoice.pdf", "application/pdf",
                new byte[] {'M', 'Z', 0, 0});
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS", program).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message", is("Only PDF, JPG and PNG files can be uploaded.")))
                .andExpect(jsonPath("$.problems[0].step", is(4)));
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS", pdf("photo.png")).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message", containsString("does not match")));
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PHOTOS",
                        new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0])).with(agent1()))
                .andExpect(jsonPath("$.problems[0].message", is("The file is empty.")));
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "MEDICAL_INVOICE", pdf("x.pdf")).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message",
                        is("\"Itemised medical invoice\" is not needed for a Home claim.")));
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "PASSPORT", pdf("x.pdf")).with(agent1()))
                .andExpect(status().isBadRequest());
    }

    /// A document takes at most 5 files.
    @Test
    void atMostFiveFilesPerDocument() throws Exception {
        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "CLAIM_FORM", pdf("page" + i + ".pdf"))
                            .with(agent1()))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(upload(mockMvc, "/api/claims/6/files", "CLAIM_FORM", pdf("page6.pdf")).with(agent1()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message", containsString("at most 5 files")));
    }

    /// The rework payout cannot be resubmitted until the rejected bank details are replaced; a new file makes the
    /// document undecided again, and then it can go back for review.
    @Test
    void replacingARejectedPayoutDocument() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, post("/api/payouts/3/submit")).with(agent2()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.problems[0].message",
                        is("Replace \"Payee bank details\": the claims team did not accept it.")));

        mockMvc.perform(upload(mockMvc, "/api/payouts/3/files", "BANK_DETAILS", pdf("bank letter signed.pdf"))
                        .with(agent2()))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/payouts/3").with(agent2()))
                .andExpect(jsonPath("$.documents[1].documentType", is("BANK_DETAILS")))
                .andExpect(jsonPath("$.documents[1].decision").doesNotExist())
                .andExpect(jsonPath("$.documents[0].decision", is("ACCEPTED")));
        mockMvc.perform(get("/api/payouts/3/files").with(agent2()))
                .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(withCsrf(mockMvc, post("/api/payouts/3/submit")).with(agent2()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UNDER_REVIEW")));
    }

    /// Uploads need the CSRF token and a file part.
    @Test
    void uploadsNeedCsrfAndAFile() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                        "/api/claims/6/files").file(pdf("x.pdf")).param("documentType", "PHOTOS").with(agent1()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, post("/api/claims/6/files")).with(agent1())
                        .contentType(MediaType.MULTIPART_FORM_DATA).param("documentType", "PHOTOS"))
                .andExpect(status().isBadRequest());
    }

    /// agent1 (owns claims 3 and 6).
    ///
    /// @return the post-processor
    private static RequestPostProcessor agent1() {
        return user("agent1").roles("AGENT");
    }

    /// agent2 (owns payout 3 and claim 9).
    ///
    /// @return the post-processor
    private static RequestPostProcessor agent2() {
        return user("agent2").roles("AGENT");
    }

    /// claims1.
    ///
    /// @return the post-processor
    private static RequestPostProcessor claims1() {
        return user("claims1").roles("CLAIMS_TEAM");
    }

    /// reader1.
    ///
    /// @return the post-processor
    private static RequestPostProcessor reader1() {
        return user("reader1").roles("REPORT_READER");
    }
}
