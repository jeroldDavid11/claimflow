package com.claimflow.file;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/// Database access for uploaded files. Spring Data derived queries only.
public interface DocumentFileRepository extends JpaRepository<DocumentFile, Long> {

    /// A claim's own active files (not its payouts' files), oldest first.
    ///
    /// @param claimId the claim
    /// @return the files
    List<DocumentFile> findByClaimIdAndPayoutIdIsNullAndActiveTrueOrderByUploadedOnAscIdAsc(Long claimId);

    /// A payout's active files, oldest first.
    ///
    /// @param payoutId the payout
    /// @return the files
    List<DocumentFile> findByPayoutIdAndActiveTrueOrderByUploadedOnAscIdAsc(Long payoutId);

    /// How many active files a claim document has.
    ///
    /// @param claimId      the claim
    /// @param documentType the document
    /// @return the count
    long countByClaimIdAndPayoutIdIsNullAndDocumentTypeAndActiveTrue(Long claimId, String documentType);

    /// How many active files a payout document has.
    ///
    /// @param payoutId     the payout
    /// @param documentType the document
    /// @return the count
    long countByPayoutIdAndDocumentTypeAndActiveTrue(Long payoutId, String documentType);
}
