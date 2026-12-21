package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.storage.InMemoryStoredFiles;
import com.insurance.vehicle.common.storage.StoredFile;
import com.insurance.vehicle.modules.ai.service.DocumentTextExtractor;
import com.insurance.vehicle.modules.ai.service.LocalOcrService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class DocumentTextExtractorEncryptionTest {

    @Test
    void readsTheEncryptedTextStoredInPlaceOfAPolicyPdf() {
        InMemoryStoredFiles files = new InMemoryStoredFiles();
        DocumentTextExtractor extractor = new DocumentTextExtractor(mock(LocalOcrService.class), files.service);

        files.service.save("policies/p1/documents/a.pdf", StoredFile.Kind.TEXT, "text/plain",
                "Policy Number: POL-1".getBytes(StandardCharsets.UTF_8));

        // what is in the database is not readable text
        byte[] raw = files.rows.get("policies/p1/documents/a.pdf").getData();
        assertFalse(new String(raw, StandardCharsets.ISO_8859_1).contains("POL-1"));
        assertEquals("Policy Number: POL-1", extractor.extractText("/uploads/policies/p1/documents/a.pdf"));
    }

    @Test
    void readsAStoredTextFile() {
        InMemoryStoredFiles files = new InMemoryStoredFiles();
        DocumentTextExtractor extractor = new DocumentTextExtractor(mock(LocalOcrService.class), files.service);
        files.service.save("policies/p1/documents/n.txt", StoredFile.Kind.FILE, "text/plain",
                "Policy Number: OLD-2".getBytes(StandardCharsets.UTF_8));
        assertEquals("Policy Number: OLD-2", extractor.extractText("/uploads/policies/p1/documents/n.txt"));
    }

    @Test
    void aMissingDocumentIsABadRequest() {
        InMemoryStoredFiles files = new InMemoryStoredFiles();
        DocumentTextExtractor extractor = new DocumentTextExtractor(mock(LocalOcrService.class), files.service);
        assertThrows(BadRequestException.class, () -> extractor.extractText("/uploads/policies/p1/documents/none.pdf"));
    }
}
