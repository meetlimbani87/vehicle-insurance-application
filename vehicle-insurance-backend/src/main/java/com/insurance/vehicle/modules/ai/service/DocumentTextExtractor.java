package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.FileStorageException;
import com.insurance.vehicle.common.storage.StoredFile;
import com.insurance.vehicle.common.storage.StoredFileService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class DocumentTextExtractor {
    private final LocalOcrService localOcr;
    private final StoredFileService storedFiles;

    public DocumentTextExtractor(LocalOcrService localOcr, StoredFileService storedFiles) {
        this.localOcr = localOcr;
        this.storedFiles = storedFiles;
    }

    public String extractText(String documentUrl) {
        return extractText(documentUrl, false);
    }

    public String extractText(String documentUrl, boolean local) {
        if (documentUrl == null || documentUrl.isBlank()) {
            throw new BadRequestException("Document URL is required for AI extraction");
        }

        StoredFileService.Content stored = storedFiles.find(documentUrl)
                .orElseThrow(() -> new BadRequestException("Policy document not found: " + documentUrl));

        // PDFs uploaded for a policy are not kept: their text was extracted at upload time.
        if (stored.kind() == StoredFile.Kind.TEXT) {
            return new String(stored.bytes(), StandardCharsets.UTF_8);
        }

        String fileName = stored.path().toLowerCase();
        byte[] bytes = stored.bytes();
        if (fileName.endsWith(".pdf")) {
            return extractTextFromPdf(bytes, local);
        } else if (fileName.endsWith(".txt") || fileName.endsWith(".json") || fileName.endsWith(".csv")) {
            return new String(bytes, StandardCharsets.UTF_8);
        } else if (isImage(fileName)) {
            if (local) {
                return localOcr.ocrImageBytes(bytes, fileName.substring(fileName.lastIndexOf('.')));
            }
            return "Policy Document Image: " + fileName.substring(fileName.lastIndexOf('/') + 1);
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
