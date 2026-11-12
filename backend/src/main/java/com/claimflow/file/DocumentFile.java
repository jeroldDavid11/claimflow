package com.claimflow.file;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/// One uploaded file for a claim or payout document (like a row of the `DE_Documents` library in Deceased
/// Estates). The bytes are kept separately in [FileContent], so lists of files never load them.
///
/// A removed file is only marked inactive, so the audit trail keeps it.
///
/// A JPA entity, so getters and setters rather than `@Data` (see `Claim`).
@Entity
@Table(name = "document_file")
@Getter
@Setter
@NoArgsConstructor
public class DocumentFile {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// The claim the file belongs to (also set for payout files).
    @Column(nullable = false)
    private Long claimId;

    /// The payout the file belongs to, or `null` for a claim document.
    private Long payoutId;

    /// The document it is for: a `RequiredDocument` code for claims, a `PayoutDocType` code for payouts.
    @Column(nullable = false, length = 30)
    private String documentType;

    /// The cleaned-up original file name.
    @Column(nullable = false, length = 100)
    private String fileName;

    /// The kind worked out from the file's first bytes.
    @Column(nullable = false, length = 50)
    private String contentType;

    /// The size in bytes.
    @Column(nullable = false)
    private long sizeBytes;

    /// The SHA-256 of the bytes, as hex (for checking a download matches the upload).
    @Column(nullable = false, length = 64)
    private String sha256;

    /// The row in `file_content` holding the bytes.
    @Column(nullable = false)
    private Long contentId;

    /// `false` once the owner has removed it.
    @Column(nullable = false)
    private boolean active;

    /// Sign-in name of who uploaded it.
    @Column(nullable = false, length = 50)
    private String uploadedBy;

    /// When it was uploaded.
    @Column(nullable = false)
    private Instant uploadedOn;

    /// Sign-in name of who removed it, or `null`.
    @Column(length = 50)
    private String removedBy;

    /// When it was removed, or `null`.
    private Instant removedOn;
}
