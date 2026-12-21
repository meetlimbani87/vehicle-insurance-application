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
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

@Component
public class UploadEncryptionMigrator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UploadEncryptionMigrator.class);
    private static final String TEMP_SUFFIX = ".enc-tmp";

    private final FileEncryptionService encryption;
    private final Path root;

    public UploadEncryptionMigrator(FileEncryptionService encryption, @Value("${app.upload.dir}") String uploadDir) {
        this.encryption = encryption;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!Files.isDirectory(root)) {
            return;
        }
        if (!encryption.isConfigured()) {
            log.warn("File encryption key is not configured: stored uploads are NOT being encrypted and new uploads will be refused.");
            return;
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(Files::isRegularFile).filter(p -> !p.getFileName().toString().endsWith(TEMP_SUFFIX)).toList();
        }
        int converted = 0;
        for (Path file : files) {
            byte[] bytes = Files.readAllBytes(file);
            if (encryption.isEncrypted(bytes)) {
                continue;
            }
            byte[] encrypted = encryption.encrypt(bytes);
            if (!Arrays.equals(encryption.decrypt(encrypted), bytes)) {
                log.error("Encryption check failed for {}; file left unchanged", file.getFileName());
                continue;
            }
            Path temp = file.resolveSibling(file.getFileName() + TEMP_SUFFIX);
            Files.write(temp, encrypted);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            converted++;
        }
        if (converted > 0) {
            log.info("Encrypted {} previously stored upload(s)", converted);
        }
    }
}
