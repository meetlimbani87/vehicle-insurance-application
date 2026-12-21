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

    private static byte[] realPng() throws IOException {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(64, 48, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    @Test
    void uploadedFile_isEncryptedInTheDatabase_andServedDecrypted() throws IOException {
        InMemoryStoredFiles db = new InMemoryStoredFiles();
        LocalFileStorageService storage = new LocalFileStorageService(db.service);

        String url = storage.store(new MockMultipartFile("file", "damage.png", "image/png", realPng()), "claims/abc/photos");

        byte[] stored = db.rows.get(url.substring("/uploads/".length())).getData();
        assertTrue(db.encryption.isEncrypted(stored));

        UploadController controller = new UploadController(db.service);
        var response = controller.serve("/" + url.substring("/uploads/".length()));
        assertNotNull(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(response.getBody())));
        assertEquals("image/jpeg", String.valueOf(response.getHeaders().getContentType()));
        String cache = String.valueOf(response.getHeaders().getCacheControl());
        assertTrue(cache.contains("private") && cache.contains("max-age=86400"), cache);
    }

    @Test
    void uploadController_blocksPathTraversal_missingFiles_andTextOnlyPdfs() {
        InMemoryStoredFiles db = new InMemoryStoredFiles();
        UploadController controller = new UploadController(db.service);
        assertThrows(ResourceNotFoundException.class, () -> controller.serve("/../secret-outside.txt"));
        assertThrows(ResourceNotFoundException.class, () -> controller.serve("/nope.png"));

        db.service.save("policies/p1/documents/a.pdf", StoredFile.Kind.TEXT, "text/plain", "text".getBytes());
        assertThrows(ResourceNotFoundException.class, () -> controller.serve("/policies/p1/documents/a.pdf"));
    }

    @Test
    void importer_copiesDiskFilesIntoTheDatabase_once_andLeavesTheDiskFileAlone(@TempDir Path dir) throws Exception {
        InMemoryStoredFiles db = new InMemoryStoredFiles();
        LocalFileStorageService storage = new LocalFileStorageService(db.service);
        Path photos = Files.createDirectories(dir.resolve("claims/c1/photos"));
        byte[] png = realPng();
        Files.write(photos.resolve("old.png"), png);                       // old plain file
        Files.write(photos.resolve("enc.png"), db.encryption.encrypt(png)); // old encrypted file
        LegacyUploadImporter importer = new LegacyUploadImporter(db.encryption, db.service, storage, dir.toString(), true);

        importer.run(null);
        assertTrue(db.service.exists("claims/c1/photos/old.png"));
        assertTrue(db.service.exists("claims/c1/photos/enc.png"));
        assertTrue(Files.exists(photos.resolve("old.png")));

        byte[] first = db.rows.get("claims/c1/photos/old.png").getData();
        importer.run(null);
        assertSame(first, db.rows.get("claims/c1/photos/old.png").getData(), "already-imported files are left alone");
    }
}
