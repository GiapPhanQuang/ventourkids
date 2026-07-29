package com.ventourkids.integration.insightface;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.Metadata;
import com.drew.metadata.MetadataException;
import com.drew.metadata.exif.ExifIFD0Directory;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;

/**
 * Normalizes camera uploads for InsightFace: applies EXIF orientation, converts to RGB JPEG,
 * and downscales very large photos so face detection stays reliable.
 */
public final class InsightFaceImageNormalizer {

    private static final int MAX_DIMENSION = 2048;
    private static final float JPEG_QUALITY = 0.95f;

    private InsightFaceImageNormalizer() {
    }

    public static byte[] normalize(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            return bytes;
        }

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        if (decoded == null) {
            return null;
        }

        int orientation = readExifOrientation(bytes);
        BufferedImage oriented = applyExifOrientation(decoded, orientation);
        BufferedImage resized = downscaleIfNeeded(oriented);
        BufferedImage rgb = toRgb(resized);

        return writeJpeg(rgb);
    }

    public static byte[] normalizeOrOriginal(byte[] bytes) {
        try {
            byte[] normalized = normalize(bytes);
            return normalized != null ? normalized : bytes;
        } catch (IOException exception) {
            return bytes;
        }
    }

    private static int readExifOrientation(byte[] bytes) {
        try (InputStream input = new ByteArrayInputStream(bytes)) {
            Metadata metadata = ImageMetadataReader.readMetadata(input);
            ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (directory != null && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (ImageProcessingException | IOException | MetadataException | RuntimeException ignored) {
            // Fall back to pixel data as-is when EXIF metadata is unavailable.
        }
        return 1;
    }

    private static BufferedImage applyExifOrientation(BufferedImage image, int orientation) {
        return switch (orientation) {
            case 2 -> transform(image, -1, 1, 0, 0);
            case 3 -> transform(image, -1, -1, image.getWidth(), image.getHeight());
            case 4 -> transform(image, 1, -1, 0, image.getHeight());
            case 5 -> transform(rotate(image, 90), -1, 1, 0, 0);
            case 6 -> rotate(image, 90);
            case 7 -> transform(rotate(image, 270), -1, 1, 0, 0);
            case 8 -> rotate(image, 270);
            default -> image;
        };
    }

    private static BufferedImage transform(
            BufferedImage image,
            double scaleX,
            double scaleY,
            double translateX,
            double translateY) {
        int width = image.getWidth();
        int height = image.getHeight();
        BufferedImage transformed = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = transformed.createGraphics();
        try {
            AffineTransform affine = new AffineTransform();
            affine.scale(scaleX, scaleY);
            affine.translate(translateX, translateY);
            graphics.drawImage(image, affine, null);
        } finally {
            graphics.dispose();
        }
        return transformed;
    }

    private static BufferedImage rotate(BufferedImage image, int degrees) {
        int radians = switch (degrees) {
            case 90 -> 1;
            case 180 -> 2;
            case 270 -> 3;
            default -> 0;
        };
        int width = image.getWidth();
        int height = image.getHeight();
        int newWidth = radians % 2 == 0 ? width : height;
        int newHeight = radians % 2 == 0 ? height : width;

        BufferedImage rotated = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rotated.createGraphics();
        try {
            AffineTransform affine = new AffineTransform();
            switch (radians) {
                case 1 -> {
                    affine.translate(newWidth, 0);
                    affine.rotate(Math.PI / 2);
                }
                case 2 -> {
                    affine.translate(width, height);
                    affine.rotate(Math.PI);
                }
                case 3 -> {
                    affine.translate(0, newHeight);
                    affine.rotate(3 * Math.PI / 2);
                }
                default -> {
                }
            }
            graphics.drawImage(image, affine, null);
        } finally {
            graphics.dispose();
        }
        return rotated;
    }

    private static BufferedImage downscaleIfNeeded(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int longestSide = Math.max(width, height);
        if (longestSide <= MAX_DIMENSION) {
            return image;
        }

        double scale = (double) MAX_DIMENSION / longestSide;
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));
        BufferedImage resized = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }

    private static BufferedImage toRgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB) {
            return image;
        }
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return rgb;
    }

    private static byte[] writeJpeg(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            if (!ImageIO.write(image, "jpg", output)) {
                return null;
            }
            return output.toByteArray();
        }

        ImageWriter writer = writers.next();
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if (params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), params);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }
}
