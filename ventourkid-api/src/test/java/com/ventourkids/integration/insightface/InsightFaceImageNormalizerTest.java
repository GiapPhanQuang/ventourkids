package com.ventourkids.integration.insightface;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class InsightFaceImageNormalizerTest {

    @Test
    void normalizeConvertsPngToJpeg() throws Exception {
        byte[] pngBytes = encodePng(800, 600, Color.RED);

        byte[] normalized = InsightFaceImageNormalizer.normalize(pngBytes);

        assertThat(normalized).isNotNull();
        assertThat(normalized.length).isGreaterThan(0);
        assertThat(normalized[0]).isEqualTo((byte) 0xFF);
        assertThat(normalized[1]).isEqualTo((byte) 0xD8);
    }

    @Test
    void normalizeOrOriginalReturnsOriginalWhenImageCannotBeDecoded() {
        byte[] invalid = "not-an-image".getBytes();

        byte[] normalized = InsightFaceImageNormalizer.normalizeOrOriginal(invalid);

        assertThat(normalized).isSameAs(invalid);
    }

    private static byte[] encodePng(int width, int height, Color color) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
