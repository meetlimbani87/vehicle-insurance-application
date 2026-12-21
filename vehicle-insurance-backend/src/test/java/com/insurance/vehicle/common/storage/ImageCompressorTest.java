package com.insurance.vehicle.common.storage;

import com.insurance.vehicle.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ImageCompressorTest {

    private static byte[] encode(BufferedImage img, String format) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, format, bos);
        return bos.toByteArray();
    }

    private static BufferedImage noisy(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random r = new Random(1);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setRGB(x, y, r.nextInt(0xFFFFFF));
        return img;
    }

    /** Inserts an EXIF APP1 segment carrying only the Orientation tag right after the JPEG SOI. */
    private static byte[] withExifOrientation(byte[] jpeg, int orientation) {
        ByteBuffer tiff = ByteBuffer.allocate(26);
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8);
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        tiff.putInt(0);
        byte[] t = tiff.array();
        int len = 2 + 6 + t.length;
        ByteBuffer app1 = ByteBuffer.allocate(2 + len);
        app1.put((byte) 0xFF).put((byte) 0xE1).putShort((short) len);
        app1.put(new byte[]{'E', 'x', 'i', 'f', 0, 0}).put(t);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.writeBytes(app1.array());
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    @Test
    void aLargePhotoIsShrunkToTheCapAndStaysUnderOneMegabyte() throws Exception {
        byte[] input = encode(noisy(3200, 2400), "png");
        ImageCompressor.Result r = ImageCompressor.compress(input);

        assertEquals("image/jpeg", r.contentType());
        assertEquals(".jpg", r.extension());
        assertTrue(r.bytes().length <= ImageCompressor.MAX_STORED_BYTES, "size " + r.bytes().length);
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(r.bytes()));
        assertEquals(1600, out.getWidth());
        assertEquals(1200, out.getHeight());
    }

    @Test
    void aSmallImageIsNotUpscaled() throws Exception {
        ImageCompressor.Result r = ImageCompressor.compress(encode(noisy(300, 200), "png"));
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(r.bytes()));
        assertEquals(300, out.getWidth());
        assertEquals(200, out.getHeight());
    }

    @Test
    void aTransparentPngGetsAWhiteBackground() throws Exception {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        ImageCompressor.Result r = ImageCompressor.compress(encode(img, "png"));
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(r.bytes()));
        Color c = new Color(out.getRGB(20, 20));
        assertTrue(c.getRed() > 240 && c.getGreen() > 240 && c.getBlue() > 240);
    }

    @Test
    void notAnImageIsRejected() {
        assertThrows(BadRequestException.class, () -> ImageCompressor.compress("MZ not an image".getBytes()));
    }

    @Test
    void absurdResolutionIsRejectedBeforeDecoding() throws Exception {
        BufferedImage huge = new BufferedImage(7000, 7000, BufferedImage.TYPE_BYTE_GRAY);
        assertThrows(BadRequestException.class, () -> ImageCompressor.compress(encode(huge, "png")));
    }

    @Test
    void exifRotationIsApplied() throws Exception {
        // 200 wide x 100 tall, red block in the top-left corner. EXIF 6 = "rotate 90 clockwise to view",
        // so the stored result must be 100 wide x 200 tall with the red block in the top-right.
        BufferedImage img = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 200, 100);
        g.setColor(Color.RED);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        byte[] jpeg = withExifOrientation(encode(img, "jpg"), 6);
        assertEquals(6, ImageCompressor.jpegOrientation(jpeg));

        BufferedImage out = ImageIO.read(new ByteArrayInputStream(ImageCompressor.compress(jpeg).bytes()));
        assertEquals(100, out.getWidth());
        assertEquals(200, out.getHeight());
        Color topRight = new Color(out.getRGB(90, 10));
        Color topLeft = new Color(out.getRGB(10, 10));
        assertTrue(topRight.getRed() > 200 && topRight.getGreen() < 80, "red block should be top-right");
        assertTrue(topLeft.getGreen() > 200, "top-left should be white");
    }

    @Test
    void exifRotation180AndCounterClockwiseWork() throws Exception {
        BufferedImage img = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 200, 100);
        g.setColor(Color.RED);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        byte[] base = encode(img, "jpg");

        BufferedImage r3 = ImageIO.read(new ByteArrayInputStream(ImageCompressor.compress(withExifOrientation(base, 3)).bytes()));
        assertEquals(200, r3.getWidth());
        Color bottomRight = new Color(r3.getRGB(190, 90));
        assertTrue(bottomRight.getRed() > 200 && bottomRight.getGreen() < 80, "orientation 3: red goes bottom-right");

        BufferedImage r8 = ImageIO.read(new ByteArrayInputStream(ImageCompressor.compress(withExifOrientation(base, 8)).bytes()));
        assertEquals(100, r8.getWidth());
        assertEquals(200, r8.getHeight());
        Color bottomLeft = new Color(r8.getRGB(10, 190));
        assertTrue(bottomLeft.getRed() > 200 && bottomLeft.getGreen() < 80, "orientation 8: red goes bottom-left");
    }

    @Test
    void aSmallWebpIsKeptAsIsAndABigOneIsRejected() {
        byte[] small = new byte[2000];
        System.arraycopy(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}, 0, small, 0, 12);
        assertEquals("image/webp", ImageCompressor.compress(small).contentType());

        byte[] big = new byte[ImageCompressor.MAX_STORED_BYTES + 10];
        System.arraycopy(small, 0, big, 0, 12);
        assertThrows(BadRequestException.class, () -> ImageCompressor.compress(big));
    }
}
