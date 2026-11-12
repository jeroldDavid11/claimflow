package com.claimflow.file;

import com.claimflow.security.CurrentUser;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/// Document files API. Signed-in users only; the service checks who may see, upload, download or remove.
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class FileController {

    /// File rules.
    private final FileService fileService;

    /// Lists a claim's files.
    ///
    /// @param authentication the signed-in user
    /// @param claimId        the claim
    /// @return the files
    @GetMapping("/claims/{claimId:\\d+}/files")
    public List<FileInfo> listForClaim(Authentication authentication, @PathVariable @Positive long claimId) {
        return fileService.listForClaim(CurrentUser.from(authentication), claimId);
    }

    /// Uploads a file for a claim document (the claim's owner, while draft or rework).
    ///
    /// @param authentication the signed-in user
    /// @param claimId        the claim
    /// @param documentType   the document code, e.g. `CLAIM_FORM`
    /// @param file           the file
    /// @return the stored file
    @PostMapping(value = "/claims/{claimId:\\d+}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileInfo uploadForClaim(Authentication authentication, @PathVariable @Positive long claimId,
            @RequestParam @Pattern(regexp = "[A-Z_]{1,30}") String documentType,
            @RequestPart("file") MultipartFile file) {
        return fileService.uploadForClaim(CurrentUser.from(authentication), claimId, documentType, file);
    }

    /// Lists a payout's files.
    ///
    /// @param authentication the signed-in user
    /// @param payoutId       the payout
    /// @return the files
    @GetMapping("/payouts/{payoutId:\\d+}/files")
    public List<FileInfo> listForPayout(Authentication authentication, @PathVariable @Positive long payoutId) {
        return fileService.listForPayout(CurrentUser.from(authentication), payoutId);
    }

    /// Uploads a file for a payout document (the payout's owner, while draft or rework).
    ///
    /// @param authentication the signed-in user
    /// @param payoutId       the payout
    /// @param documentType   the document code, e.g. `INVOICE`
    /// @param file           the file
    /// @return the stored file
    @PostMapping(value = "/payouts/{payoutId:\\d+}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileInfo uploadForPayout(Authentication authentication, @PathVariable @Positive long payoutId,
            @RequestParam @Pattern(regexp = "[A-Z_]{1,30}") String documentType,
            @RequestPart("file") MultipartFile file) {
        return fileService.uploadForPayout(CurrentUser.from(authentication), payoutId, documentType, file);
    }

    /// Downloads a file (always as an attachment, never shown in the page).
    ///
    /// @param authentication the signed-in user
    /// @param id             the file
    /// @return the file
    @GetMapping("/files/{id:\\d+}")
    public ResponseEntity<byte[]> download(Authentication authentication, @PathVariable @Positive long id) {
        DownloadedFile file = fileService.download(CurrentUser.from(authentication), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }

    /// Removes a file (the owner, while draft or rework).
    ///
    /// @param authentication the signed-in user
    /// @param id             the file
    @DeleteMapping("/files/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(Authentication authentication, @PathVariable @Positive long id) {
        fileService.remove(CurrentUser.from(authentication), id);
    }
}
