package com.claimflow.file;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/// The bytes of an uploaded file, loaded only for a download.
///
/// A JPA entity, so getters and setters rather than `@Data` (see `Claim`).
@Entity
@Table(name = "file_content")
@Getter
@Setter
@NoArgsConstructor
public class FileContent {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// The file's bytes.
    @Lob
    @Column(nullable = false)
    private byte[] content;
}
