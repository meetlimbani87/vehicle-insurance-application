package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.FileStorageException;
import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class FileEncryptionTest {

    private static String newKey() {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        return Base64.getEncoder().encodeToString(k);
    }

    private FileEncryptionService service(String key) {
        FileEncryptionService s = new FileEncryptionService();
        ReflectionTestUtils.setField(s, "keyBase64", key);
        s.init();
        return s;
    }

    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};

    @Test
    void roundTrip_returnsTheOriginalBytes() {
        FileEncryptionService s = service(newKey());
        byte[] enc = s.encrypt(PNG);
        assertTrue(s.isEncrypted(enc));
        assertArrayEquals(PNG, s.decrypt(enc));
    }

    @Test
    void encryptedBytes_doNotContainThePlaintext_andDifferEveryTime() {
        FileEncryptionService s = service(newKey());
        byte[] plain = "very recognisable plaintext content for the policy document".getBytes(StandardCharsets.UTF_8);
        byte[] a = s.encrypt(plain);
        byte[] b = s.encrypt(plain);
        assertFalse(new String(a, StandardCharsets.ISO_8859_1).contains("recognisable"));
        assertFalse(Arrays.equals(a, b), "a fresh random IV is used for every file");
    }

    @Test
    void tamperedFile_isRejected() {
        FileEncryptionService s = service(newKey());
        byte[] enc = s.encrypt(PNG);
        enc[enc.length - 3] ^= 0x01;
        assertThrows(FileStorageException.class, () -> s.decrypt(enc));
    }

    @Test
    void wrongKey_cannotDecrypt() {
        byte[] enc = service(newKey()).encrypt(PNG);
        assertThrows(FileStorageException.class, () -> service(newKey()).decrypt(enc));
    }

    @Test
    void legacyPlainFile_isReturnedAsIs() {
        FileEncryptionService s = service(newKey());
        assertFalse(s.isEncrypted(PNG));
        assertArrayEquals(PNG, s.decrypt(PNG));
    }

    @Test
    void withoutAKey_nothingIsEverStoredInPlaintext() {
        FileEncryptionService s = service("");
        assertFalse(s.isConfigured());
        assertThrows(FileStorageException.class, () -> s.encrypt(PNG));
    }

    @Test
    void badKeys_failFastAtStartup() {
        assertThrows(IllegalStateException.class, () -> service("not-base64!!"));
        assertThrows(IllegalStateException.class, () -> service(Base64.getEncoder().encodeToString(new byte[16])));
    }

    @Test
    void uploadedFile_isEncryptedOnDisk_andServedDecrypted(@TempDir Path dir) throws IOException {
        FileEncryptionService enc = service(newKey());
        LocalFileStorageService storage = new LocalFileStorageService(enc);
        ReflectionTestUtils.setField(storage, "uploadDir", dir.toString());

        String url = storage.store(new MockMultipartFile("file", "damage.png", "image/png", PNG), "claims/abc/photos");
        Path onDisk = dir.resolve(url.substring("/uploads/".length()));

        byte[] stored = Files.readAllBytes(onDisk);
        assertTrue(enc.isEncrypted(stored));
        assertFalse(Arrays.equals(stored, PNG));

        UploadController controller = new UploadController(enc, dir.toString());
        var response = controller.serve("/" + url.substring("/uploads/".length()));
        assertArrayEquals(PNG, response.getBody());
        assertEquals("image/png", String.valueOf(response.getHeaders().getContentType()));
        assertTrue(String.valueOf(response.getHeaders().getCacheControl()).contains("no-store"));
    }

    @Test
    void uploadController_blocksPathTraversal_andMissingFiles(@TempDir Path dir) throws IOException {
        Path outside = dir.getParent().resolve("secret-outside.txt");
        Files.writeString(outside, "secret");
        try {
            UploadController controller = new UploadController(service(newKey()), dir.toString());
            assertThrows(ResourceNotFoundException.class, () -> controller.serve("/../secret-outside.txt"));
            assertThrows(ResourceNotFoundException.class, () -> controller.serve("/nope.png"));
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    void migrator_encryptsExistingPlainFiles_once(@TempDir Path dir) throws Exception {
        FileEncryptionService enc = service(newKey());
        Path plain = dir.resolve("old.png");
        Files.write(plain, PNG);
        UploadEncryptionMigrator migrator = new UploadEncryptionMigrator(enc, dir.toString());

        migrator.run(null);
        byte[] after = Files.readAllBytes(plain);
        assertTrue(enc.isEncrypted(after));
        assertArrayEquals(PNG, enc.decrypt(after));

        migrator.run(null);
        assertArrayEquals(after, Files.readAllBytes(plain), "already-encrypted files are left alone");
    }
}
