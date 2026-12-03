package com.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageThumbnailGeneratorTest {

    private final ImageThumbnailGenerator generator = new ImageThumbnailGenerator();

    @TempDir
    Path tempDir;

    @Test
    void largeImageIsShrunkToMaxEdgeKeepingAspectRatio() throws IOException {
        Path source = writeImage("large.jpg", jpeg(1000, 500, false));
        Path thumb = tempDir.resolve("large_thumb.jpg");

        assertThat(generator.generate(source, thumb)).isTrue();

        BufferedImage result = ImageIO.read(thumb.toFile());
        assertThat(result.getWidth()).isEqualTo(320);
        assertThat(result.getHeight()).isEqualTo(160);
    }

    @Test
    void smallImageIsNotEnlarged() throws IOException {
        Path source = writeImage("small.jpg", jpeg(100, 50, false));
        Path thumb = tempDir.resolve("small_thumb.jpg");

        assertThat(generator.generate(source, thumb)).isTrue();

        BufferedImage result = ImageIO.read(thumb.toFile());
        assertThat(result.getWidth()).isEqualTo(100);
        assertThat(result.getHeight()).isEqualTo(50);
    }

    @Test
    void exifOrientationIsAppliedSoPortraitPhotoStaysPortrait() throws IOException {
        // スマホの縦向き写真と同じく「画素は横長 + EXIF Orientation=6（90度回転して表示）」
        Path source = writeImage("portrait.jpg", jpeg(800, 400, true));
        Path thumb = tempDir.resolve("portrait_thumb.jpg");

        assertThat(generator.generate(source, thumb)).isTrue();

        BufferedImage result = ImageIO.read(thumb.toFile());
        assertThat(result.getWidth()).isEqualTo(160);
        assertThat(result.getHeight()).isEqualTo(320);
    }

    @Test
    void transparentPngIsConvertedToJpegWithWhiteBackground() throws IOException {
        BufferedImage png = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(png, "png", out);
        Path source = writeImage("transparent.png", out.toByteArray());
        Path thumb = tempDir.resolve("transparent_thumb.jpg");

        assertThat(generator.generate(source, thumb)).isTrue();

        BufferedImage result = ImageIO.read(thumb.toFile());
        assertThat(result.getWidth()).isEqualTo(320);
        Color pixel = new Color(result.getRGB(10, 10));
        assertThat(pixel.getRed()).isGreaterThan(240);
        assertThat(pixel.getGreen()).isGreaterThan(240);
        assertThat(pixel.getBlue()).isGreaterThan(240);
    }

    @Test
    void brokenImageReturnsFalseAndLeavesNoFile() throws IOException {
        Path source = writeImage("broken.jpg", "not an image".getBytes());
        Path thumb = tempDir.resolve("broken_thumb.jpg");

        assertThat(generator.generate(source, thumb)).isFalse();
        assertThat(thumb).doesNotExist();
    }

    @Test
    void supportsOnlyFormatsReadableByImageIo() {
        assertThat(generator.supports("image/jpeg")).isTrue();
        assertThat(generator.supports("image/png")).isTrue();
        assertThat(generator.supports(null)).isFalse();
        assertThat(generator.supports("application/octet-stream")).isFalse();
    }

    private Path writeImage(String name, byte[] bytes) throws IOException {
        Path path = tempDir.resolve(name);
        Files.write(path, bytes);
        return path;
    }

    private byte[] jpeg(int width, int height, boolean rotate90ByExif) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.GRAY);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        byte[] jpeg = out.toByteArray();
        return rotate90ByExif ? insertExifOrientation(jpeg, 6) : jpeg;
    }

    /** JFIF(APP0) の直後に、Orientation タグだけを持つ Exif(APP1) セグメントを挿入する */
    private byte[] insertExifOrientation(byte[] jpeg, int orientation) {
        byte[] app1 = {
            (byte) 0xFF, (byte) 0xE1, 0x00, 0x22,             // APP1, length=34
            'E', 'x', 'i', 'f', 0x00, 0x00,                   // Exif header
            'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08,     // TIFF header (big endian), IFD0 offset=8
            0x00, 0x01,                                       // 1 entry
            0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01,   // tag=Orientation, type=SHORT, count=1
            0x00, (byte) orientation, 0x00, 0x00,             // value
            0x00, 0x00, 0x00, 0x00                            // next IFD offset
        };
        int insertAt = 2; // SOI の直後
        if ((jpeg[2] & 0xFF) == 0xFF && (jpeg[3] & 0xFF) == 0xE0) {
            int app0Length = ((jpeg[4] & 0xFF) << 8) | (jpeg[5] & 0xFF);
            insertAt = 4 + app0Length;
        }
        byte[] result = new byte[jpeg.length + app1.length];
        System.arraycopy(jpeg, 0, result, 0, insertAt);
        System.arraycopy(app1, 0, result, insertAt, app1.length);
        System.arraycopy(jpeg, insertAt, result, insertAt + app1.length, jpeg.length - insertAt);
        return result;
    }
}
