package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Shrinks uploaded photos before they are stored: longest side capped, re-encoded as JPEG,
 * and the phone's EXIF rotation applied (re-encoding drops the EXIF tag, so without this
 * portrait photos would show up sideways).
 */
public final class ImageCompressor {

    /** Longest side of a stored image, in pixels. */
    public static final int MAX_DIMENSION = 1600;
    /** Refuse images that would need too much memory to decode (width x height). */
    public static final long MAX_PIXELS = 40_000_000L;
    /** A stored image is never larger than this. */
    public static final int MAX_STORED_BYTES = 1024 * 1024;

    private static final float[] QUALITY_STEPS = {0.80f, 0.70f, 0.60f, 0.50f};

    public record Result(byte[] bytes, String contentType, String extension) {
    }

    private ImageCompressor() {
    }

    public static Result compress(byte[] input) {
        if (isWebp(input)) {
            // The JDK cannot decode WEBP, so it is kept as is, but only when already small.
            if (input.length > MAX_STORED_BYTES) {
                throw new BadRequestException("This WEBP image is too large. Please upload a JPG or PNG, or a WEBP under 1MB.");
            }
            return new Result(input, "image/webp", ".webp");
        }

        BufferedImage source = decode(input);
        int orientation = jpegOrientation(input);
        BufferedImage current = render(source, orientation, MAX_DIMENSION);
        byte[] out = encodeJpeg(current, QUALITY_STEPS[0]);
        for (int i = 1; i < QUALITY_STEPS.length && out.length > MAX_STORED_BYTES; i++) {
            out = encodeJpeg(current, QUALITY_STEPS[i]);
        }
        if (out.length > MAX_STORED_BYTES) {
            current = render(source, orientation, MAX_DIMENSION * 3 / 4);
            out = encodeJpeg(current, QUALITY_STEPS[QUALITY_STEPS.length - 1]);
        }
        if (out.length > MAX_STORED_BYTES) {
            throw new BadRequestException("This image is too detailed to compress below 1MB. Please upload a smaller photo.");
        }
        return new Result(out, "image/jpeg", ".jpg");
    }

    /** Magic-byte sniffing, so a renamed file is not accepted as an image. */
    public static boolean isWebp(byte[] b) {
        return b != null && b.length > 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static BufferedImage decode(byte[] input) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new BadRequestException("The file is not a valid JPG, PNG or WEBP image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_PIXELS) {
                    throw new BadRequestException("The image resolution is too high. Please upload a smaller photo.");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new BadRequestException("The file is not a valid JPG, PNG or WEBP image.");
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BadRequestException bre) {
                throw bre;
            }
            throw new BadRequestException("The file could not be read as an image.");
        }
    }

    /** Applies the EXIF orientation, scales so the longest side is at most maxDim, flattens onto white. */
    private static BufferedImage render(BufferedImage src, int orientation, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = orientation >= 5 && orientation <= 8;
        int orientedW = swap ? h : w;
        int orientedH = swap ? w : h;
        double scale = Math.min(1.0, (double) maxDim / Math.max(orientedW, orientedH));
        int destW = Math.max(1, (int) Math.round(orientedW * scale));
        int destH = Math.max(1, (int) Math.round(orientedH * scale));

        AffineTransform t = new AffineTransform();
        t.scale(scale, scale);
        t.concatenate(orientationTransform(orientation, w, h));

        BufferedImage dest = new BufferedImage(destW, destH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dest.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, destW, destH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, t, null);
        } finally {
            g.dispose();
        }
        return dest;
    }

    static AffineTransform orientationTransform(int orientation, int w, int h) {
        AffineTransform t = new AffineTransform();
        switch (orientation) {
            case 2 -> { t.scale(-1, 1); t.translate(-w, 0); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.scale(1, -1); t.translate(0, -h); }
            case 5 -> { t.rotate(-Math.PI / 2); t.scale(-1, 1); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { }
        }
        return t;
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bos)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
            out.flush();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new BadRequestException("The image could not be compressed.");
        } finally {
            writer.dispose();
        }
    }

    /** Reads the EXIF orientation (1-8) of a JPEG; 1 (no change) for anything else. */
    static int jpegOrientation(byte[] b) {
        if (b == null || b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) {
            return 1;
        }
        int pos = 2;
        while (pos + 4 <= b.length) {
            if ((b[pos] & 0xFF) != 0xFF) {
                return 1;
            }
            int marker = b[pos + 1] & 0xFF;
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                pos += 2;
                continue;
            }
            if (marker == 0xDA || marker == 0xD9) {
                return 1;
            }
            int len = ((b[pos + 2] & 0xFF) << 8) | (b[pos + 3] & 0xFF);
            if (len < 2) {
                return 1;
            }
            if (marker == 0xE1 && pos + 4 + 6 <= b.length && len >= 8
                    && b[pos + 4] == 'E' && b[pos + 5] == 'x' && b[pos + 6] == 'i' && b[pos + 7] == 'f') {
                return readExifOrientation(b, pos + 10, Math.min(b.length, pos + 2 + len));
            }
            pos += 2 + len;
        }
        return 1;
    }

    private static int readExifOrientation(byte[] b, int tiff, int end) {
        if (tiff + 8 > end) {
            return 1;
        }
        boolean little;
        if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
            little = true;
        } else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        long ifd = u32(b, tiff + 4, little);
        long entriesAt = tiff + ifd;
        if (ifd < 8 || entriesAt + 2 > end) {
            return 1;
        }
        int count = u16(b, (int) entriesAt, little);
        for (int i = 0; i < count; i++) {
            int entry = (int) entriesAt + 2 + i * 12;
            if (entry + 12 > end) {
                return 1;
            }
            if (u16(b, entry, little) == 0x0112) {
                int value = u16(b, entry + 8, little);
                return value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int at, boolean little) {
        int a = b[at] & 0xFF;
        int c = b[at + 1] & 0xFF;
        return little ? (c << 8) | a : (a << 8) | c;
    }

    private static long u32(byte[] b, int at, boolean little) {
        long v = 0;
        for (int i = 0; i < 4; i++) {
            int x = b[at + (little ? 3 - i : i)] & 0xFF;
            v = (v << 8) | x;
        }
        return v;
    }
}
