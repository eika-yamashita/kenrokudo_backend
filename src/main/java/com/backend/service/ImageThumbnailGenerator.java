package com.backend.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import net.coobird.thumbnailator.Thumbnails;

/**
 * 一覧表示用のサムネイル画像（JPEG）を生成する。
 * スマートフォン写真の EXIF Orientation を反映し、画素自体を正しい向きに回転してから縮小する。
 */
@Component
public class ImageThumbnailGenerator {

    /** サムネイルの長辺(px) */
    static final int MAX_EDGE = 320;
    static final float JPEG_QUALITY = 0.8f;

    private static final Logger log = LoggerFactory.getLogger(ImageThumbnailGenerator.class);

    /**
     * Java 標準の ImageIO で読み込める形式か（WebP などは読み込めないため生成対象外）。
     */
    public boolean supports(String contentType) {
        return contentType != null && ImageIO.getImageReadersByMIMEType(contentType).hasNext();
    }

    /**
     * サムネイルを生成する。失敗しても例外は投げず false を返す（呼び出し側は元画像で代替表示する）。
     */
    public boolean generate(Path source, Path destination) {
        try {
            // EXIF の向きを反映した元サイズの画像
            BufferedImage oriented = Thumbnails.of(source.toFile())
                .scale(1.0)
                .useExifOrientation(true)
                .asBufferedImage();

            // 元画像が小さい場合は拡大しない
            BufferedImage resized = Math.max(oriented.getWidth(), oriented.getHeight()) > MAX_EDGE
                ? Thumbnails.of(oriented).size(MAX_EDGE, MAX_EDGE).asBufferedImage()
                : oriented;

            Files.createDirectories(destination.getParent());
            Thumbnails.of(toOpaqueRgb(resized))
                .scale(1.0)
                .outputFormat("jpg")
                .outputQuality(JPEG_QUALITY)
                .toFile(destination.toFile());
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("Failed to generate thumbnail: source={}, reason={}", source, e.toString());
            try {
                Files.deleteIfExists(destination);
            } catch (IOException ignored) {
            }
            return false;
        }
    }

    /** JPEG は透過を扱えないため、透過部分を白で塗りつぶした RGB 画像に変換する */
    private BufferedImage toOpaqueRgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB) {
            return image;
        }
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return rgb;
    }
}
