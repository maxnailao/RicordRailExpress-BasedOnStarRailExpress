package io.wifi.starrailexpress.mapbackground;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;

public final class MapBackgroundImage {
    private static final int TRANSFER_DIMENSION = 1600;

    private MapBackgroundImage() {
    }

    static byte[] compress(Path source) throws IOException {
        BufferedImage original;
        try (var input = new FileImageInputStream(source.toFile())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Unsupported image format: " + source);
            }
            ImageReader reader = readers.next();
            try {
                setInput(reader, input, MapBackgroundNetwork.MAX_DIMENSION);
                original = reader.read(0);
            } finally {
                reader.dispose();
            }
        }
        int longestEdge = Math.min(TRANSFER_DIMENSION, Math.max(original.getWidth(), original.getHeight()));
        for (int limit = longestEdge; limit > 0; limit = limit * 3 / 4) {
            byte[] jpeg = encodeJpeg(original, limit);
            if (jpeg.length <= MapBackgroundNetwork.MAX_TRANSFER_BYTES) {
                return jpeg;
            }
        }
        throw new IOException("Could not fit map background into the transfer limit");
    }

    private static byte[] encodeJpeg(BufferedImage original, int longestEdge) throws IOException {
        double scale = (double) longestEdge / Math.max(original.getWidth(), original.getHeight());
        int width = Math.max(1, (int) Math.round(original.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(original.getHeight() * scale));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = scaled.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(original, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }

        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        try (var output = new MemoryCacheImageOutputStream(encoded)) {
            if (!ImageIO.write(scaled, "jpeg", output)) {
                throw new IOException("No JPEG writer available");
            }
        }
        return encoded.toByteArray();
    }

    public static BufferedImage decode(byte[] encoded) throws IOException {
        return readJpeg(encoded, TRANSFER_DIMENSION);
    }

    public static BufferedImage decodeThumbnail(byte[] encoded) throws IOException {
        return readJpeg(encoded, 384);
    }

    public static void validate(byte[] encoded) throws IOException {
        readJpeg(encoded, 0);
    }

    private static BufferedImage readJpeg(byte[] encoded, int limit) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(encoded))) {
            ImageReader reader = ImageIO.getImageReadersByFormatName("jpeg").next();
            try {
                setInput(reader, input, TRANSFER_DIMENSION);
                if (limit == 0) return null;
                int edge = Math.max(reader.getWidth(0), reader.getHeight(0));
                int step = (edge + limit - 1) / limit;
                var params = reader.getDefaultReadParam();
                params.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, params);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void setInput(ImageReader reader, ImageInputStream input, int maxDimension) throws IOException {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 1 || height < 1 || width > maxDimension || height > maxDimension
                || width * height > MapBackgroundNetwork.MAX_PIXELS) {
            throw new IOException("Unsupported map background dimensions: " + width + "x" + height);
        }
    }
}
