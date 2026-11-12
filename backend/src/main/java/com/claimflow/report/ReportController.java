package com.claimflow.report;

import com.claimflow.security.CurrentUser;
import jakarta.validation.constraints.Pattern;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/// Reports API: the claims team and report readers only (the service checks the role).
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    /// The CSV media type, in UTF-8.
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    /// Report rules.
    private final ReportService reportService;

    /// Dashboard figures.
    private final DashboardService dashboardService;

    /// The reports and the choices their filters offer.
    ///
    /// @param authentication the signed-in user
    /// @return the reports
    @GetMapping
    public List<ReportDefinition> definitions(Authentication authentication) {
        return reportService.definitions(CurrentUser.from(authentication));
    }

    /// The claims dashboard: headline figures and chart data for submitted claims.
    ///
    /// @param authentication the signed-in user
    /// @param from           first submitted date included, `yyyy-mm-dd`
    /// @param to             last submitted date included, `yyyy-mm-dd`
    /// @return the dashboard
    @GetMapping("/dashboard")
    public ClaimsDashboard dashboard(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return dashboardService.claims(CurrentUser.from(authentication), from, to);
    }

    /// Runs a report.
    ///
    /// @param authentication the signed-in user
    /// @param code           the report, e.g. `claims`
    /// @param from           first date included, `yyyy-mm-dd`
    /// @param to             last date included, `yyyy-mm-dd`
    /// @param status         a status code the report offers
    /// @param type           a type code the report offers
    /// @return the report table
    @GetMapping("/{code:[a-z]+}")
    public ReportTable run(
            Authentication authentication,
            @PathVariable String code,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z_]{0,30}") String status,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z_]{0,30}") String type) {
        return reportService.run(CurrentUser.from(authentication), code, new ReportFilter(from, to, status, type));
    }

    /// Exports a report as a CSV file (a POST, because every export is logged).
    ///
    /// @param authentication the signed-in user
    /// @param code           the report, e.g. `claims`
    /// @param from           first date included, `yyyy-mm-dd`
    /// @param to             last date included, `yyyy-mm-dd`
    /// @param status         a status code the report offers
    /// @param type           a type code the report offers
    /// @return the CSV file as a download
    @PostMapping("/{code:[a-z]+}/export")
    public ResponseEntity<String> export(
            Authentication authentication,
            @PathVariable String code,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z_]{0,30}") String status,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z_]{0,30}") String type) {
        ReportFile file = reportService.export(CurrentUser.from(authentication), code,
                new ReportFilter(from, to, status, type));
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }
}
