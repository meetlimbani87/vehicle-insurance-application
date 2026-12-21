package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.FileStorageException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

@Service
public class FileEncryptionService {

    private static final byte[] MAGIC = "VIENC1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int MIN_LENGTH = MAGIC.length + IV_LENGTH + TAG_BITS / 8;

    @Value("${app.upload.encryption-key:}")
    private String keyBase64;

    private final SecureRandom random = new SecureRandom();
    private SecretKeySpec key;

    @PostConstruct
    void init() {
        if (keyBase64 == null || keyBase64.isBlank()) {
            return;
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(keyBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("app.upload.encryption-key is not valid base64", e);
        }
        if (raw.length != 32) {
            throw new IllegalStateException("app.upload.encryption-key must decode to exactly 32 bytes (AES-256)");
        }
        key = new SecretKeySpec(raw, "AES");
    }

    public boolean isConfigured() {
        return key != null;
    }

    public boolean isEncrypted(byte[] data) {
        if (data == null || data.length < MIN_LENGTH) {
            return false;
        }
        return Arrays.equals(Arrays.copyOfRange(data, 0, MAGIC.length), MAGIC);
    }

    public byte[] encrypt(byte[] plain) {
        requireKey();
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(MAGIC);
            byte[] cipherText = cipher.doFinal(plain);
            byte[] out = new byte[MAGIC.length + IV_LENGTH + cipherText.length];
            System.arraycopy(MAGIC, 0, out, 0, MAGIC.length);
            System.arraycopy(iv, 0, out, MAGIC.length, IV_LENGTH);
            System.arraycopy(cipherText, 0, out, MAGIC.length + IV_LENGTH, cipherText.length);
            return out;
        } catch (GeneralSecurityException e) {
            throw new FileStorageException("Failed to encrypt the file", e);
        }
    }

    public byte[] decrypt(byte[] data) {
        if (!isEncrypted(data)) {
            return data;
        }
        requireKey();
        try {
            byte[] iv = Arrays.copyOfRange(data, MAGIC.length, MAGIC.length + IV_LENGTH);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(MAGIC);
            return cipher.doFinal(data, MAGIC.length + IV_LENGTH, data.length - MAGIC.length - IV_LENGTH);
        } catch (GeneralSecurityException e) {
            throw new FileStorageException("The stored file could not be decrypted (wrong key or the file was changed)", e);
        }
    }

    public byte[] readDecrypted(Path file) {
        try {
            return decrypt(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new FileStorageException("Failed to read the stored file", e);
        }
    }

    public void writeEncrypted(Path file, byte[] plain) {
        try {
            Files.write(file, encrypt(plain));
        } catch (IOException e) {
            throw new FileStorageException("Failed to store the file", e);
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new FileStorageException("File encryption is not configured. Set app.upload.encryption-key (32 random bytes, base64).", null);
        }
    }
}
