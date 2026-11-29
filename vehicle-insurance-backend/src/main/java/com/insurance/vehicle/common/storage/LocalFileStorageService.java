package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.FileStorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class LocalFileStorageService {
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp", ".pdf");
    private static final int MAX_FILES_PER_UPLOAD = 5;

    @Value("${app.upload.dir}")
    private String uploadDir;

    private final FileEncryptionService encryption;

    public LocalFileStorageService(FileEncryptionService encryption) {
        this.encryption = encryption;
    }

    public String store(MultipartFile file, String subDir) {
        validate(file);

        try {
            Path targetDir = Path.of(uploadDir, subDir);
            Files.createDirectories(targetDir);

            String extension = extractExtension(file.getOriginalFilename());
            String storedName = UUID.randomUUID() + extension;
            Path targetFile = targetDir.resolve(storedName);

            encryption.writeEncrypted(targetFile, file.getBytes());

            return "/uploads/" + subDir + "/" + storedName;
        } catch (IOException e) {
            throw new FileStorageException("Failed to store uploaded file", e);
        }
    }

    public void validateBatchSize(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("No files were provided");
        }
        if (files.size() > MAX_FILES_PER_UPLOAD) {
            throw new BadRequestException("You can upload at most " + MAX_FILES_PER_UPLOAD + " files at a time");
        }
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file was provided");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("\"" + file.getOriginalFilename() + "\" is too large. Maximum allowed size is 5MB per file.");
        }
        String extension = extractExtension(file.getOriginalFilename()).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BadRequestException("\"" + file.getOriginalFilename() + "\" is not an allowed file type. Allowed: JPG, PNG, WEBP, PDF.");
        }
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int dotIndex = originalFilename.lastIndexOf('.');
        return dotIndex >= 0 ? originalFilename.substring(dotIndex) : "";
    }
}
