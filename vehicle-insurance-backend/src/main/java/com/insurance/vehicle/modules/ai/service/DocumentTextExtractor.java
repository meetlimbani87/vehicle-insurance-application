package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.FileStorageException;
import com.insurance.vehicle.common.storage.FileEncryptionService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class DocumentTextExtractor {
    private final LocalOcrService localOcr;
    private final FileEncryptionService encryption;

    @Value("${app.upload.dir}")
    private String uploadDir;

    public DocumentTextExtractor(LocalOcrService localOcr, FileEncryptionService encryption) {
        this.localOcr = localOcr;
        this.encryption = encryption;
    }

    public String extractText(String documentUrl) {
        return extractText(documentUrl, false);
    }

    public String extractText(String documentUrl, boolean local) {
        if (documentUrl == null || documentUrl.isBlank()) {
            throw new BadRequestException("Document URL is required for AI extraction");
        }

        String relativePath = documentUrl;
        if (relativePath.startsWith("/uploads/")) {
            relativePath = relativePath.substring("/uploads/".length());
        } else if (relativePath.startsWith("/")) {
            relativePath = relativePath.substring(1);
        }

        Path filePath = Path.of(uploadDir, relativePath);
        File file = filePath.toFile();

        if (!file.exists() || !file.isFile()) {
            throw new BadRequestException("Policy document file not found on disk at: " + relativePath);
        }

        String fileName = file.getName().toLowerCase();
        byte[] bytes = encryption.readDecrypted(filePath);
        if (fileName.endsWith(".pdf")) {
            return extractTextFromPdf(bytes, local);
        } else if (fileName.endsWith(".txt") || fileName.endsWith(".json") || fileName.endsWith(".csv")) {
            return new String(bytes, StandardCharsets.UTF_8);
        } else if (isImage(fileName)) {
            if (local) {
                return localOcr.ocrImageBytes(bytes, fileName.substring(fileName.lastIndexOf('.')));
            }
            return "Policy Document Image: " + file.getName();
        } else {
            throw new BadRequestException("Unsupported document type for AI extraction: " + fileName);
        }
    }

    private String extractTextFromPdf(byte[] bytes, boolean local) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document);
            if (text == null || text.trim().isEmpty()) {
                if (local) {
                    return localOcr.ocrPdf(bytes);
                }
                return "PDF document contains no machine-readable text (scanned image).";
            }
            return text.trim();
        } catch (IOException e) {
            throw new FileStorageException("Failed to extract text from PDF document", e);
        }
    }

    public String extractTextFromMultipartFile(org.springframework.web.multipart.MultipartFile file) {
        return extractTextFromMultipartFile(file, false);
    }

    public String extractTextFromMultipartFile(org.springframework.web.multipart.MultipartFile file, boolean local) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file was provided");
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        try {
            if (fileName.endsWith(".pdf")) {
                byte[] bytes = file.getBytes();
                try (PDDocument document = Loader.loadPDF(bytes)) {
                    String text = new PDFTextStripper().getText(document);
                    if (text == null || text.trim().isEmpty()) {
                        return local ? localOcr.ocrPdf(bytes) : "PDF document contains no machine-readable text.";
                    }
                    return text.trim();
                }
            }
            if (isImage(fileName)) {
                if (local) {
                    String suffix = fileName.substring(fileName.lastIndexOf('.'));
                    return localOcr.ocrImageBytes(file.getBytes(), suffix);
                }
                return "Policy Document Image: " + file.getOriginalFilename();
            }
            return new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new FileStorageException("Failed to read the uploaded document", e);
        }
    }

    private boolean isImage(String fileName) {
        return fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png") || fileName.endsWith(".webp");
    }
}
