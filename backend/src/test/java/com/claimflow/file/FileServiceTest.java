package com.claimflow.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.claimflow.claim.RequiredDocument;
import com.claimflow.common.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/// Tests for [FileService]'s file checks and [FileKind] (no database needed). The upload rules are tested end
/// to end in [FileApiTest].
class FileServiceTest {

    /// 10 MB.
    private static final long TEN_MB = 10L * 1024 * 1024;

    /// The start of a PDF.
    private static final byte[] PDF = "%PDF-1.7 rest".getBytes(StandardCharsets.US_ASCII);

    /// The start of a PNG.
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};

    /// The start of a JPEG.
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};

    /// The start of a Windows program.
    private static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0};

    /// The kind comes from the first bytes.
    @Test
    void detectsTheKindFromTheContent() {
        assertEquals(Optional.of(FileKind.PDF), FileKind.detect(PDF));
        assertEquals(Optional.of(FileKind.PNG), FileKind.detect(PNG));
        assertEquals(Optional.of(FileKind.JPEG), FileKind.detect(JPEG));
        assertEquals(Optional.empty(), FileKind.detect(EXE));
        assertEquals(Optional.empty(), FileKind.detect(new byte[] {'%', 'P'}));
    }

    /// Good files pass, with any case of name ending, and JPEGs may end in .jpg or .jpeg.
    @Test
    void acceptsGoodFiles() {
        assertEquals(FileKind.PDF, FileService.check(PDF, "invoice.PDF", TEN_MB));
        assertEquals(FileKind.PNG, FileService.check(PNG, "photo.png", TEN_MB));
        assertEquals(FileKind.JPEG, FileService.check(JPEG, "photo.jpg", TEN_MB));
        assertEquals(FileKind.JPEG, FileService.check(JPEG, "photo.jpeg", TEN_MB));
    }

    /// Empty, too big, the wrong kind, or a name that hides the real kind are refused with a clear message.
    @Test
    void refusesBadFiles() {
        assertEquals("The file is empty.",
                assertThrows(IllegalArgumentException.class,
                        () -> FileService.check(new byte[0], "a.pdf", TEN_MB)).getMessage());
        assertEquals("The file is bigger than 10 MB.",
                assertThrows(IllegalArgumentException.class,
                        () -> FileService.check(new byte[(int) TEN_MB + 1], "a.pdf", TEN_MB)).getMessage());
        assertEquals("Only PDF, JPG and PNG files can be uploaded.",
                assertThrows(IllegalArgumentException.class,
                        () -> FileService.check(EXE, "invoice.pdf", TEN_MB)).getMessage());
        assertEquals("The file name does not match its contents (it is a PDF file).",
                assertThrows(IllegalArgumentException.class,
                        () -> FileService.check(PDF, "invoice.png", TEN_MB)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> FileService.check(PDF, "invoice", TEN_MB));
    }

    /// A file exactly at the limit is accepted.
    @Test
    void acceptsAFileAtTheLimit() {
        byte[] content = new byte[1024];
        System.arraycopy(PDF, 0, content, 0, PDF.length);

        assertEquals(FileKind.PDF, FileService.check(content, "a.pdf", 1024));
    }

    /// Names lose folders and odd characters, are shortened keeping the ending, and are never empty.
    @Test
    void cleansFileNames() {
        assertEquals("invoice.pdf", FileService.cleanName("C:\\Users\\me\\invoice.pdf"));
        assertEquals("passwd", FileService.cleanName("../../etc/passwd"));
        assertEquals("my_invoice_ (1).pdf", FileService.cleanName("my<invoice> (1).pdf"));
        assertEquals("hidden.pdf", FileService.cleanName("...hidden.pdf"));
        assertEquals("document", FileService.cleanName(null));
        assertEquals("document", FileService.cleanName("///"));
        String longName = FileService.cleanName("a".repeat(150) + ".pdf");
        assertEquals(FileService.MAX_NAME_LENGTH, longName.length());
        assertTrue(longName.endsWith(".pdf"));
    }

    /// Unknown document codes are bad requests.
    @Test
    void parsesDocumentCodes() {
        assertEquals(RequiredDocument.PHOTOS, FileService.parse(RequiredDocument.class, "PHOTOS"));
        assertThrows(BadRequestException.class, () -> FileService.parse(RequiredDocument.class, "PASSPORT"));
    }

    /// The hash is SHA-256 in hex.
    @Test
    void hashesWithSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                FileService.sha256("abc".getBytes(StandardCharsets.US_ASCII)));
    }
}
