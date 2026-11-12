package com.claimflow.file;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;

/// The kinds of file that can be uploaded. A file's kind is worked out from its first bytes (its "magic number"),
/// never from its name or the type the browser claims, so a renamed program cannot pass as a PDF.
@Getter
public enum FileKind {
    // A PDF document: starts with "%PDF-"
    PDF("application/pdf", Set.of("pdf"), new byte[] {'%', 'P', 'D', 'F', '-'}),
    // A PNG image: starts with the 8-byte PNG signature
    PNG("image/png", Set.of("png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}),
    // A JPEG image: starts with FF D8 FF
    JPEG("image/jpeg", Set.of("jpg", "jpeg"), new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

    /// The media type sent with downloads.
    private final String contentType;

    /// The file name endings allowed for this kind (lower case, without the dot).
    private final Set<String> extensions;

    /// The bytes every file of this kind starts with.
    private final byte[] magic;

    /// Creates a file kind.
    ///
    /// @param contentType the media type
    /// @param extensions  the allowed name endings
    /// @param magic       the first bytes
    FileKind(String contentType, Set<String> extensions, byte[] magic) {
        this.contentType = contentType;
        this.extensions = extensions;
        this.magic = magic;
    }

    /// Works out a file's kind from its first bytes.
    ///
    /// @param content the file's bytes
    /// @return the kind, or empty when it is not an allowed kind
    public static Optional<FileKind> detect(byte[] content) {
        return Arrays.stream(values()).filter(kind -> startsWith(content, kind.magic)).findFirst();
    }

    /// The bytes every file of this kind starts with (a copy).
    ///
    /// @return the first bytes
    public byte[] getMagic() {
        return magic.clone();
    }

    /// Whether the content starts with the given bytes.
    ///
    /// @param content the content
    /// @param prefix  the bytes to look for
    /// @return `true` when the content starts with them
    private static boolean startsWith(byte[] content, byte[] prefix) {
        if (content.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (content[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
