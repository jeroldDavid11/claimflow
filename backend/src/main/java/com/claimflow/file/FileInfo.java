package com.claimflow.file;

import java.time.Instant;

/// An uploaded file as the documents step lists it.
///
/// @param id            database ID (used to download or remove it)
/// @param documentType  the document code it is for
/// @param fileName      the file name
/// @param contentType   its kind, e.g. `application/pdf`
/// @param sizeBytes     its size in bytes
/// @param uploadedBy    who uploaded it
/// @param uploadedOn    when
/// @param canRemove     whether the signed-in user may remove it
public record FileInfo(
        Long id,
        String documentType,
        String fileName,
        String contentType,
        long sizeBytes,
        String uploadedBy,
        Instant uploadedOn,
        boolean canRemove) {

    /// Builds the list row for a file.
    ///
    /// @param file      the file
    /// @param canRemove whether the user may remove it
    /// @return the list row
    public static FileInfo from(DocumentFile file, boolean canRemove) {
        return new FileInfo(file.getId(), file.getDocumentType(), file.getFileName(), file.getContentType(),
                file.getSizeBytes(), file.getUploadedBy(), file.getUploadedOn(), canRemove);
    }
}
