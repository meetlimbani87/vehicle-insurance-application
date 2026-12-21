package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.common.exception.BadRequestException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@Service
public class LocalOcrService {
    private static final Logger log = LoggerFactory.getLogger(LocalOcrService.class);
    private static final int MAX_PDF_PAGES = 5;

    @Value("${ai.local.tesseract-path:tesseract}")
    private String tesseractPath;

    private volatile Boolean available;

    public boolean isAvailable() {
        Boolean a = available;
        if (a == null) {
            a = probe();
            available = a;
        }
        return a;
    }

    private boolean probe() {
        try {
            Process p = new ProcessBuilder(tesseractPath, "--version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public String ocrImage(Path image) {
        requireTesseract();
        return runTesseract(image);
    }

    public String ocrPdf(byte[] pdfBytes) {
        requireTesseract();
        StringBuilder text = new StringBuilder();
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            PDFRenderer renderer = new PDFRenderer(doc);
            int pages = Math.min(doc.getNumberOfPages(), MAX_PDF_PAGES);
            for (int i = 0; i < pages; i++) {
                BufferedImage img = renderer.renderImageWithDPI(i, 200, ImageType.GRAY);
                Path tmp = Files.createTempFile("ocr-page-", ".png");
                try {
                    ImageIO.write(img, "png", tmp.toFile());
                    text.append(runTesseract(tmp)).append('\n');
                } finally {
                    Files.deleteIfExists(tmp);
                }
            }
        } catch (IOException e) {
            throw new BadRequestException("Could not read the scanned PDF for OCR: " + e.getMessage());
        }
        return text.toString().trim();
    }

    public String ocrImageBytes(byte[] bytes, String suffix) {
        requireTesseract();
        try {
            Path tmp = Files.createTempFile("ocr-upload-", suffix);
            try {
                Files.write(tmp, bytes);
                return runTesseract(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new BadRequestException("Could not read the image for OCR: " + e.getMessage());
        }
    }

    private void requireTesseract() {
        if (!isAvailable()) {
            throw new BadRequestException("Local mode needs Tesseract OCR to read photos and scanned PDFs, but it was not found on this machine. "
                    + "Install it (Windows: winget install UB-Mannheim.TesseractOCR) or set ai.local.tesseract-path.");
        }
    }

    private String runTesseract(Path image) {
        try {
            Process p = new ProcessBuilder(tesseractPath, image.toAbsolutePath().toString(), "stdout", "-l", "eng")
                    .redirectErrorStream(false).start();
            byte[] out = p.getInputStream().readAllBytes();
            if (!p.waitFor(90, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new BadRequestException("Local OCR timed out.");
            }
            if (p.exitValue() != 0) {
                log.warn("tesseract exited with {}", p.exitValue());
                throw new BadRequestException("Local OCR failed to read this file.");
            }
            return new String(out, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new BadRequestException("Local OCR could not run: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BadRequestException("Local OCR was interrupted.");
        }
    }
}
