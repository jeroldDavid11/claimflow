package com.claimflow.file;

import org.springframework.data.jpa.repository.JpaRepository;

/// Database access for file bytes.
public interface FileContentRepository extends JpaRepository<FileContent, Long> {
}
