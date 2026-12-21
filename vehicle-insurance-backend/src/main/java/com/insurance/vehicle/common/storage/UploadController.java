package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

@RestController
public class UploadController {

    private final FileEncryptionService encryption;
    private final Path root;

    public UploadController(FileEncryptionService encryption, @Value("${app.upload.dir}") String uploadDir) {
        this.encryption = encryption;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @GetMapping("/uploads/{*path}")
    public ResponseEntity<byte[]> serve(@PathVariable String path) {
        String relative = path.startsWith("/") ? path.substring(1) : path;
        Path file = root.resolve(relative).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("File not found");
        }
        byte[] data = encryption.readDecrypted(file);
        return ResponseEntity.ok()
                .contentType(mediaTypeFor(file.getFileName().toString()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(data);
    }

    private MediaType mediaTypeFor(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return MediaType.IMAGE_JPEG;
        if (n.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        if (n.endsWith(".pdf")) return MediaType.APPLICATION_PDF;
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
