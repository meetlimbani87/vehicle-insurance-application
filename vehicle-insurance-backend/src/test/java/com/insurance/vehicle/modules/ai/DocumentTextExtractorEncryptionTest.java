package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.common.storage.FileEncryptionService;
import com.insurance.vehicle.modules.ai.service.DocumentTextExtractor;
import com.insurance.vehicle.modules.ai.service.LocalOcrService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;

class DocumentTextExtractorEncryptionTest {

    @Test
    void readsAnEncryptedStoredDocument_andStillReadsOldPlainOnes(@TempDir Path dir) throws Exception {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        FileEncryptionService enc = new FileEncryptionService();
        ReflectionTestUtils.setField(enc, "keyBase64", Base64.getEncoder().encodeToString(k));
        ReflectionTestUtils.invokeMethod(enc, "init");

        DocumentTextExtractor extractor = new DocumentTextExtractor(mock(LocalOcrService.class), enc);
        ReflectionTestUtils.setField(extractor, "uploadDir", dir.toString());

        Path encrypted = dir.resolve("policy.txt");
        enc.writeEncrypted(encrypted, "Policy Number: POL-1".getBytes(StandardCharsets.UTF_8));
        assertFalse(new String(Files.readAllBytes(encrypted), StandardCharsets.ISO_8859_1).contains("POL-1"));
        assertEquals("Policy Number: POL-1", extractor.extractText("/uploads/policy.txt"));

        Files.writeString(dir.resolve("old.txt"), "Policy Number: OLD-2");
        assertEquals("Policy Number: OLD-2", extractor.extractText("/uploads/old.txt"));
    }
}
