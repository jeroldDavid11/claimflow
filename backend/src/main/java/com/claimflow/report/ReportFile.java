package com.claimflow.report;

/// An exported report, ready to download.
///
/// @param fileName the file name, e.g. `ClaimFlow-claims-20261112-171500.csv`
/// @param content  the CSV text
/// @param rowCount how many rows it holds (without the heading row)
public record ReportFile(String fileName, String content, int rowCount) {
}
