package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Saves and loads uploaded files in Postgres. Everything is encrypted at rest. */
@Service
public class StoredFileService {

    /** A stored file with its bytes already decrypted. */
    public record Content(String path, StoredFile.Kind kind, String contentType, byte[] bytes) {
    }

    private final StoredFileRepository repository;
    private final FileEncryptionService encryption;

    public StoredFileService(StoredFileRepository repository, FileEncryptionService encryption) {
        this.repository = repository;
        this.encryption = encryption;
    }

    /**
     * Turns "/uploads/claims/x.jpg", "/api/uploads/claims/x.jpg", "claims/x.jpg" or a full
     * URL into the key used in the table ("claims/x.jpg").
     */
    public static String normalize(String urlOrPath) {
        if (urlOrPath == null || urlOrPath.isBlank()) {
            throw new BadRequestException("A file path is required");
        }
        String p = urlOrPath.trim();
        int q = p.indexOf('?');
        if (q >= 0) {
            p = p.substring(0, q);
        }
        int marker = p.indexOf("/uploads/");
        if (marker >= 0) {
            p = p.substring(marker + "/uploads/".length());
        }
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        for (String segment : p.split("/")) {
            if (segment.equals("..") || segment.equals(".") || segment.isEmpty()) {
                throw new BadRequestException("Invalid file path");
            }
        }
        return p;
    }

    public static String urlFor(String path) {
        return "/uploads/" + path;
    }

    @Transactional
    public void save(String path, StoredFile.Kind kind, String contentType, byte[] plain) {
        byte[] encrypted = encryption.encrypt(plain);
        repository.save(StoredFile.builder()
                .path(path)
                .kind(kind)
                .contentType(contentType)
                .sizeBytes(encrypted.length)
                .data(encrypted)
                .build());
    }

    @Transactional(readOnly = true)
    public Optional<Content> find(String urlOrPath) {
        String path = normalize(urlOrPath);
        return repository.findById(path)
                .map(f -> new Content(f.getPath(), f.getKind(), f.getContentType(), encryption.decrypt(f.getData())));
    }

    @Transactional(readOnly = true)
    public boolean exists(String urlOrPath) {
        return repository.existsById(normalize(urlOrPath));
    }
}
