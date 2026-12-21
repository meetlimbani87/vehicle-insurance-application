package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;

/** Reads the text layer of an uploaded PDF. */
public final class PdfText {

    /** Only the first pages are read; policy documents are short. */
    public static final int MAX_PAGES = 30;
    /** Upper bound on stored text, in characters. */
    public static final int MAX_CHARS = 150_000;

    private PdfText() {
    }

    public static boolean looksLikePdf(byte[] b) {
        return b != null && b.length > 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
    }

    /** Returns the text of the PDF, or null when it has no machine-readable text (a scan). */
    public static String extractOrNull(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(MAX_PAGES);
            String text = stripper.getText(document);
            if (text == null || text.isBlank()) {
                return null;
            }
            text = text.trim();
            return text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text;
        } catch (IOException e) {
            throw new BadRequestException("The PDF could not be read. It may be damaged or password protected.");
        }
    }
}
