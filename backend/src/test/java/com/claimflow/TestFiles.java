package com.claimflow;

import static com.claimflow.CsrfSupport.withCsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/// Files and upload requests for API tests.
public final class TestFiles {

    /// The start of a PDF; enough for the content check.
    public static final byte[] PDF = "%PDF-1.4\n% test file\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    /// Not instantiated.
    private TestFiles() {
    }

    /// A PDF upload.
    ///
    /// @param name the file name
    /// @return the multipart file (part name `file`)
    public static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, MediaType.APPLICATION_PDF_VALUE, PDF);
    }

    /// An upload request with the CSRF cookie and header.
    ///
    /// @param mockMvc      the web layer
    /// @param path         the upload address, e.g. `/api/claims/3/files`
    /// @param documentType the document code
    /// @param file         the file
    /// @return the request
    /// @throws Exception when the CSRF call fails
    public static MockMultipartHttpServletRequestBuilder upload(MockMvc mockMvc, String path, String documentType,
            MockMultipartFile file) throws Exception {
        return withCsrf(mockMvc, multipart(path).file(file).param("documentType", documentType));
    }
}
