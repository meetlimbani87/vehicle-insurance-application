package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

@RestController
public class UploadController {

    private final StoredFileService storedFiles;

    public UploadController(StoredFileService storedFiles) {
        this.storedFiles = storedFiles;
    }

    @GetMapping("/uploads/{*path}")
    public ResponseEntity<byte[]> serve(@PathVariable String path) {
        StoredFileService.Content content;
        try {
            content = storedFiles.find(path)
                    .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        } catch (com.insurance.vehicle.common.exception.BadRequestException e) {
            throw new ResourceNotFoundException("File not found");
        }
        if (content.kind() == StoredFile.Kind.TEXT) {
            throw new ResourceNotFoundException("The original PDF is not stored; only its text was kept.");
        }
        // Each upload has its own random name and never changes, so the browser may keep it for a day.
        // That saves a database read (and Neon transfer) every time a page shows the same photo.
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(content.bytes());
    }
}
