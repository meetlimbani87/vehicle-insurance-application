package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class LocalFileStorageServiceTest {

    private InMemoryStoredFiles files;
    private LocalFileStorageService storage;

    @BeforeEach
    void setUp() {
        files = new InMemoryStoredFiles();
        storage = new LocalFileStorageService(files.service);
    }

    private static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    private static byte[] pdfWithText(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            if (text != null) {
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(bos);
            return bos.toByteArray();
        }
    }

    @Test
    void anImageIsCompressedEncryptedAndStoredUnderAnUploadsUrl() throws Exception {
        MockMultipartFile f = new MockMultipartFile("file", "photo.png", "image/png", png(100, 80));
        String url = storage.store(f, "claims/c1/photos");

        assertTrue(url.startsWith("/uploads/claims/c1/photos/"));
        assertTrue(url.endsWith(".jpg"));
        StoredFileService.Content c = files.service.find(url).orElseThrow();
        assertEquals(StoredFile.Kind.FILE, c.kind());
        assertEquals("image/jpeg", c.contentType());
        assertNotNull(ImageIO.read(new java.io.ByteArrayInputStream(c.bytes())));
        // the stored row is ciphertext, not a JPEG
        byte[] stored = files.rows.get(StoredFileService.normalize(url)).getData();
        assertTrue(files.encryption.isEncrypted(stored));
    }

    @Test
    void aPolicyPdfIsNotKeptOnlyItsTextIsStoredEncrypted() throws Exception {
        MockMultipartFile f = new MockMultipartFile("file", "policy.pdf", "application/pdf", pdfWithText("Policy Number POL-12345"));
        String url = storage.store(f, "policies/p1/documents");

        StoredFileService.Content c = files.service.find(url).orElseThrow();
        assertEquals(StoredFile.Kind.TEXT, c.kind());
        assertTrue(new String(c.bytes(), StandardCharsets.UTF_8).contains("POL-12345"));
        byte[] stored = files.rows.get(StoredFileService.normalize(url)).getData();
        assertFalse(new String(stored, StandardCharsets.ISO_8859_1).contains("POL-12345"));
        assertFalse(new String(stored, StandardCharsets.ISO_8859_1).contains("%PDF"));
    }

    @Test
    void aScannedPolicyPdfWithNoTextIsRejectedWithAHelpfulMessage() throws Exception {
        MockMultipartFile f = new MockMultipartFile("file", "scan.pdf", "application/pdf", pdfWithText(null));
        BadRequestException e = assertThrows(BadRequestException.class, () -> storage.store(f, "policies/p1/documents"));
        assertTrue(e.getMessage().contains("scanned"));
        assertTrue(files.rows.isEmpty());
    }

    @Test
    void aClaimPdfIsKeptAsAPdf() throws Exception {
        MockMultipartFile f = new MockMultipartFile("file", "fir.pdf", "application/pdf", pdfWithText("FIR copy"));
        String url = storage.store(f, "claims/c1/documents");
        StoredFileService.Content c = files.service.find(url).orElseThrow();
        assertEquals(StoredFile.Kind.FILE, c.kind());
        assertEquals("application/pdf", c.contentType());
        assertTrue(PdfText.looksLikePdf(c.bytes()));
    }

    @Test
    void aFileRenamedToPdfOrImageIsRejected() {
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "x.pdf", "application/pdf", "not a pdf at all".getBytes()), "claims/c1/documents"));
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "x.png", "image/png", "MZ not an image".getBytes()), "claims/c1/photos"));
    }

    @Test
    void pdfsOverTwoMegabytesAndUnknownTypesAreRejected() {
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "big.pdf", "application/pdf", big), "claims/c1/documents"));
        assertThrows(BadRequestException.class, () -> storage.store(
                new MockMultipartFile("file", "run.exe", "application/octet-stream", new byte[10]), "claims/c1/documents"));
    }

    @Test
    void legacyImportKeepsTheOriginalPathAndConvertsPolicyPdfsToText() throws Exception {
        storage.importLegacy("claims/c1/photos/old.png", png(60, 60));
        assertEquals("image/jpeg", files.service.find("/uploads/claims/c1/photos/old.png").orElseThrow().contentType());

        storage.importLegacy("policies/p1/documents/old.pdf", pdfWithText("Insurer Acme"));
        assertEquals(StoredFile.Kind.TEXT, files.service.find("policies/p1/documents/old.pdf").orElseThrow().kind());

        // a scanned legacy PDF is not lost: it is imported as a file
        storage.importLegacy("policies/p1/documents/scan.pdf", pdfWithText(null));
        assertEquals(StoredFile.Kind.FILE, files.service.find("policies/p1/documents/scan.pdf").orElseThrow().kind());
    }

    @Test
    void pathsCannotEscapeTheStore() {
        assertThrows(BadRequestException.class, () -> StoredFileService.normalize("/uploads/../etc/passwd"));
        assertEquals("claims/a/b.jpg", StoredFileService.normalize("/api/uploads/claims/a/b.jpg"));
        assertEquals("claims/a/b.jpg", StoredFileService.normalize("http://host:8080/api/uploads/claims/a/b.jpg"));
    }
}
