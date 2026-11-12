package com.claimflow.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/// One CSV export of a report: who downloaded which report, with which filters, and how many rows. Reports hold
/// personal data, so every export is kept.
///
/// A JPA entity, so getters and setters rather than `@Data` (see `Claim`).
@Entity
@Table(name = "report_export")
@Getter
@Setter
@NoArgsConstructor
public class ReportExport {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// The report exported.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportType report;

    /// The filters used, e.g. `from=2026-10-01;status=REWORK`.
    @Column(nullable = false, length = 200)
    private String filters;

    /// How many rows the file held.
    @Column(nullable = false)
    private int rowCount;

    /// Sign-in name of the user who exported it.
    @Column(nullable = false, length = 50)
    private String exportedBy;

    /// When it was exported.
    @Column(nullable = false)
    private Instant exportedOn;
}
