package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.FileStorageException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Stores uploads in Postgres (table stored_files), always encrypted.
 * <ul>
 *   <li>Images are resized/re-encoded (see {@link ImageCompressor}).</li>
 *   <li>PDFs under policies/ are NOT kept: only their extracted text is stored.</li>
 *   <li>Other PDFs (claim documents) are kept as is, under a 2MB cap.</li>
 * </ul>
 * The class name is historical; the returned value is still a "/uploads/..." URL.
 */
@Service
public class LocalFileStorageService {
    /** Upload limit for a photo as sent by the user; the stored copy is much smaller. */
    private static final long MAX_IMAGE_UPLOAD_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PDF_BYTES = 2L * 1024 * 1024;

    private static final Set<String> IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp");
    private static final String PDF = ".pdf";
    private static final int MAX_FILES_PER_UPLOAD = 5;

    private final StoredFileService storedFiles;

    public LocalFileStorageService(StoredFileService storedFiles) {
        this.storedFiles = storedFiles;
    }

    public String store(MultipartFile file, String subDir) {
        validate(file);
        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (IOException e) {
            throw new FileStorageException("Failed to read the uploaded file", e);
        }
        String extension = extractExtension(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        String baseName = subDir + "/" + UUID.randomUUID();

        if (PDF.equals(extension)) {
            return storePdf(raw, baseName, subDir, file.getOriginalFilename());
        }
        return storeImage(raw, baseName, file.getOriginalFilename());
    }

    /**
     * One-time import of a file that used to live on disk. The path (and so every URL already
     * saved in the database) is kept exactly; nothing is thrown away on failure.
     */
    public void importLegacy(String path, byte[] plain) {
        String lower = path.toLowerCase(Locale.ROOT);
        String subDir = path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
        if (lower.endsWith(PDF)) {
            if (PdfText.looksLikePdf(plain) && subDir.startsWith("policies/")) {
                String text = PdfText.extractOrNull(plain);
                if (text != null) {
                    storedFiles.save(path, StoredFile.Kind.TEXT, "text/plain", text.getBytes(StandardCharsets.UTF_8));
                    return;
                }
            }
            storedFiles.save(path, StoredFile.Kind.FILE, "application/pdf", plain);
            return;
        }
        boolean image = IMAGE_EXTENSIONS.stream().anyMatch(lower::endsWith);
        if (!image) {
            return;
        }
        try {
            ImageCompressor.Result r = ImageCompressor.compress(plain);
            storedFiles.save(path, StoredFile.Kind.FILE, r.contentType(), r.bytes());
        } catch (BadRequestException e) {
            storedFiles.save(path, StoredFile.Kind.FILE, guessImageType(lower), plain);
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

    private String storeImage(byte[] raw, String baseName, String originalName) {
        ImageCompressor.Result r;
        try {
            r = ImageCompressor.compress(raw);
        } catch (BadRequestException e) {
            throw new BadRequestException("\"" + originalName + "\": " + e.getMessage());
        }
        String path = baseName + r.extension();
        storedFiles.save(path, StoredFile.Kind.FILE, r.contentType(), r.bytes());
        return StoredFileService.urlFor(path);
    }

    private String storePdf(byte[] raw, String baseName, String subDir, String originalName) {
        if (!PdfText.looksLikePdf(raw)) {
            throw new BadRequestException("\"" + originalName + "\" is not a valid PDF file.");
        }
        String path = baseName + PDF;
        if (subDir.startsWith("policies/")) {
            String text;
            try {
                text = PdfText.extractOrNull(raw);
            } catch (BadRequestException e) {
                throw new BadRequestException("\"" + originalName + "\": " + e.getMessage());
            }
            if (text == null) {
                throw new BadRequestException("\"" + originalName + "\" looks like a scanned PDF with no readable text. "
                        + "Please upload a photo of each page (JPG or PNG) instead.");
            }
            storedFiles.save(path, StoredFile.Kind.TEXT, "text/plain", text.getBytes(StandardCharsets.UTF_8));
        } else {
            storedFiles.save(path, StoredFile.Kind.FILE, "application/pdf", raw);
        }
        return StoredFileService.urlFor(path);
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file was provided");
        }
        String name = file.getOriginalFilename();
        String extension = extractExtension(name).toLowerCase(Locale.ROOT);
        boolean pdf = PDF.equals(extension);
        if (!pdf && !IMAGE_EXTENSIONS.contains(extension)) {
            throw new BadRequestException("\"" + name + "\" is not an allowed file type. Allowed: JPG, PNG, WEBP, PDF.");
        }
        if (pdf && file.getSize() > MAX_PDF_BYTES) {
            throw new BadRequestException("\"" + name + "\" is too large. Maximum allowed size for a PDF is 2MB.");
        }
        if (!pdf && file.getSize() > MAX_IMAGE_UPLOAD_BYTES) {
            throw new BadRequestException("\"" + name + "\" is too large. Maximum allowed size for an image is 5MB.");
        }
    }

    private static String guessImageType(String lowerName) {
        if (lowerName.endsWith(".png")) return "image/png";
        if (lowerName.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int dotIndex = originalFilename.lastIndexOf('.');
        return dotIndex >= 0 ? originalFilename.substring(dotIndex) : "";
    }
}
