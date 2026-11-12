package com.claimflow.file;

/// A file ready to send to the browser.
///
/// @param fileName    the file name
/// @param contentType its kind, e.g. `application/pdf`
/// @param content     its bytes
public record DownloadedFile(String fileName, String contentType, byte[] content) {
}
