package com.my4cut.domain.media.service;

import com.my4cut.domain.media.entity.MediaFile;
import com.my4cut.domain.media.entity.MediaObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PhotoThumbnailServiceTest {
    @Test
    void reducesTallPhotoByWidthWithoutCropping() throws IOException {
        var preview = PhotoThumbnailService.resize(png(1200, 3600));
        assertThat(preview.getWidth()).isEqualTo(480);
        assertThat(preview.getHeight()).isEqualTo(1440);
        assertThat(preview.getRGB(240, 1430)).isEqualTo(Color.BLUE.getRGB());
    }

    @Test
    void doesNotEnlargeSmallPhotosAndSkipsUnsupportedInput() throws IOException {
        var preview = PhotoThumbnailService.resize(png(150, 200));
        assertThat(preview.getWidth()).isEqualTo(150);
        assertThat(preview.getHeight()).isEqualTo(200);
        assertThat(PhotoThumbnailService.resize(new byte[]{1, 2, 3})).isNull();
    }

    @Test
    void encodesReadableWebp() throws Exception {
        try {
            assumeTrue(new ProcessBuilder("cwebp", "-version").redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start().waitFor() == 0, "cwebp not available");
        } catch (IOException e) {
            assumeTrue(false, "cwebp not installed");
        }
        var bytes = PhotoThumbnailService.encodeWebp(PhotoThumbnailService.resize(png(520, 260)));
        var decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(480);
        assertThat(decoded.getHeight()).isEqualTo(240);
    }

    @Test
    void previewPrefersThumbnailWithoutChangingOriginalKey() {
        var original = MediaObject.builder().fileKey("original.png").build();
        var media = MediaFile.builder().fileUrl("original.png").mediaObject(original).build();
        assertThat(media.previewFileKey()).isEqualTo("original.png");
        original.assignThumbnail("thumbnail.webp");
        assertThat(media.previewFileKey()).isEqualTo("thumbnail.webp");
        assertThat(media.getFileUrl()).isEqualTo("original.png");
    }

    private byte[] png(int width, int height) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.BLUE);
        graphics.fillRect(0, height / 2, width, height - height / 2);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
