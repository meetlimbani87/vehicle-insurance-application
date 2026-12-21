package com.insurance.vehicle.common.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Copies files that earlier versions saved in the uploads/ folder into the database (once per
 * file). The disk files are left untouched. Does nothing when the folder does not exist, so on a
 * fresh host it is a no-op.
 */
@Component
public class LegacyUploadImporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyUploadImporter.class);

    private final FileEncryptionService encryption;
    private final StoredFileService storedFiles;
    private final LocalFileStorageService storage;
    private final Path root;
    private final boolean enabled;

    public LegacyUploadImporter(FileEncryptionService encryption,
                                StoredFileService storedFiles,
                                LocalFileStorageService storage,
                                @Value("${app.upload.dir:uploads}") String uploadDir,
                                @Value("${app.upload.import-legacy:true}") boolean enabled) {
        this.encryption = encryption;
        this.storedFiles = storedFiles;
        this.storage = storage;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!enabled || !Files.isDirectory(root)) {
            return;
        }
        if (!encryption.isConfigured()) {
            log.warn("File encryption key is not configured: files in {} were not imported into the database.", root);
            return;
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        int imported = 0;
        for (Path file : files) {
            String key = root.relativize(file).toString().replace('\\', '/');
            try {
                if (storedFiles.exists(key)) {
                    continue;
                }
                storage.importLegacy(key, encryption.decrypt(Files.readAllBytes(file)));
                imported++;
            } catch (RuntimeException e) {
                log.warn("Could not import {} into the database: {}", key, e.getMessage());
            }
        }
        if (imported > 0) {
            log.info("Imported {} file(s) from {} into the database", imported, root);
        }
    }
}
