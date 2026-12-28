package com.my4cut.domain.media.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.my4cut.domain.image.service.ImageStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
class PhotoThumbnailService {
    private static final int MAX_WIDTH = 480;
    private static final int MAX_WEBP_DIMENSION = 16_383;
    private static final long MAX_SOURCE_PIXELS = 40_000_000;
    private final ImageStorageService imageStorageService;

    String store(byte[] original) {
        try {
            BufferedImage preview = resize(original);
            if (preview == null) {
                return null;
            }
            return imageStorageService.upload(encodeWebp(preview), "preview.webp", "image/webp", "media-thumbnails");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Photo thumbnail generation interrupted");
            return null;
        } catch (IOException | RuntimeException e) {
            log.warn("Photo thumbnail generation failed; using original", e);
            return null;
        }
    }

    static BufferedImage resize(byte[] original) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MAX_SOURCE_PIXELS) {
                    return null;
                }
                int orientation = orientation(original);
                boolean rotated = orientation >= 5 && orientation <= 8;
                int orientedWidth = rotated ? height : width;
                int orientedHeight = rotated ? width : height;
                double scale = Math.min(1, Math.min((double) MAX_WIDTH / orientedWidth,
                        (double) MAX_WEBP_DIMENSION / orientedHeight));
                int outWidth = Math.max(1, (int) Math.round(orientedWidth * scale));
                int outHeight = Math.max(1, (int) Math.round(orientedHeight * scale));
                BufferedImage source = reader.read(0);
                BufferedImage result = new BufferedImage(outWidth, outHeight,
                        source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = result.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.scale((double) outWidth / orientedWidth, (double) outHeight / orientedHeight);
                    graphics.drawImage(source, orient(orientation, width, height), null);
                } finally {
                    graphics.dispose();
                    source.flush();
                }
                return result;
            } finally {
                reader.dispose();
            }
        }
    }

    private static int orientation(byte[] original) throws IOException {
        try {
            var metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(original));
            var exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            Integer orientation = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return orientation == null ? 1 : orientation;
        } catch (ImageProcessingException e) {
            return 1;
        }
    }

    private static AffineTransform orient(int orientation, int width, int height) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }

    static byte[] encodeWebp(BufferedImage image) throws IOException, InterruptedException {
        Path directory = Files.createTempDirectory("my4cut-thumbnail-");
        Path input = directory.resolve("input.png");
        Path output = directory.resolve("output.webp");
        Process process = null;
        try {
            if (!ImageIO.write(image, "png", input.toFile())) {
                throw new IOException("PNG writer unavailable");
            }
            process = new ProcessBuilder("cwebp", "-quiet", "-q", "80", input.toString(), "-o", output.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("cwebp failed or timed out");
            }
            return Files.readAllBytes(output);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly().onExit().join();
            }
            Files.deleteIfExists(output);
            Files.deleteIfExists(input);
            Files.deleteIfExists(directory);
        }
    }
}
