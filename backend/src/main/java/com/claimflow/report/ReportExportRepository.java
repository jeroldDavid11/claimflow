package com.claimflow.report;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/// Database access for the export log. Spring Data derived queries only.
public interface ReportExportRepository extends JpaRepository<ReportExport, Long> {

    /// A user's exports, newest first.
    ///
    /// @param exportedBy the user's sign-in name
    /// @return the exports
    List<ReportExport> findByExportedByOrderByExportedOnDesc(String exportedBy);
}
