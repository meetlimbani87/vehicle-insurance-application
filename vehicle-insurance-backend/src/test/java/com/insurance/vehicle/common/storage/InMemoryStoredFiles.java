package com.insurance.vehicle.common.storage;

import org.springframework.test.util.ReflectionTestUtils;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A real StoredFileService + FileEncryptionService over a map instead of Postgres, for unit tests. */
public final class InMemoryStoredFiles {

    public final Map<String, StoredFile> rows = new HashMap<>();
    public final FileEncryptionService encryption;
    public final StoredFileService service;

    public InMemoryStoredFiles() {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        encryption = new FileEncryptionService();
        ReflectionTestUtils.setField(encryption, "keyBase64", Base64.getEncoder().encodeToString(k));
        ReflectionTestUtils.invokeMethod(encryption, "init");

        StoredFileRepository repo = mock(StoredFileRepository.class);
        when(repo.save(any(StoredFile.class))).thenAnswer(inv -> {
            StoredFile f = inv.getArgument(0);
            rows.put(f.getPath(), f);
            return f;
        });
        when(repo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(rows.get(inv.<String>getArgument(0))));
        when(repo.existsById(anyString())).thenAnswer(inv -> rows.containsKey(inv.<String>getArgument(0)));
        service = new StoredFileService(repo, encryption);
    }
}
