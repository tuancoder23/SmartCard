package com.smartcard.equipment.service;

import com.smartcard.equipment.model.StudentPhoto;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** Crops, resizes, encodes and validates the approved Photo v1 JPEG. */
public final class StudentPhotoService {

    public static final int PHOTO_VERSION = 0x01;
    public static final int PHOTO_FORMAT_JPEG = 0x01;
    public static final int PHOTO_WIDTH = 128;
    public static final int PHOTO_HEIGHT = 192;
    public static final int MAX_PHOTO_BYTES = 12 * 1024;
    public static final int PHOTO_INFO_BYTES = 8;

    private static final long MAX_SOURCE_BYTES = 20L * 1024L * 1024L;
    private static final float MAX_JPEG_QUALITY = 0.90F;
    private static final float MIN_JPEG_QUALITY = 0.45F;
    private static final float QUALITY_STEP = 0.05F;

    public StudentPhoto prepare(Path sourcePath) {
        if (sourcePath == null) {
            throw new IllegalArgumentException("Hãy chọn một tệp ảnh.");
        }
        try {
            long sourceLength = Files.size(sourcePath);
            if (sourceLength <= 0 || sourceLength > MAX_SOURCE_BYTES) {
                throw new IllegalArgumentException(
                        "Ảnh nguồn phải có dung lượng từ 1 byte đến 20 MB.");
            }
            BufferedImage source = ImageIO.read(sourcePath.toFile());
            if (source == null) {
                throw new IllegalArgumentException(
                        "Tệp đã chọn không phải ảnh JPEG hoặc PNG hợp lệ.");
            }
            BufferedImage normalized = cropAndResize(source);
            byte[] jpeg = encodeWithinLimit(normalized);
            return new StudentPhoto(jpeg, PHOTO_WIDTH, PHOTO_HEIGHT);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Không thể đọc hoặc xử lý tệp ảnh.", exception);
        }
    }

    public PhotoInfo decodeInfo(byte[] payload) {
        if (payload == null || payload.length != PHOTO_INFO_BYTES) {
            throw new IllegalArgumentException("Metadata Photo v1 phải có đúng 8 byte.");
        }
        ByteBuffer input = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN);
        int version = input.get() & 0xFF;
        int format = input.get() & 0xFF;
        int width = input.getShort() & 0xFFFF;
        int height = input.getShort() & 0xFFFF;
        int length = input.getShort() & 0xFFFF;
        PhotoInfo result = new PhotoInfo(version, format, width, height, length);
        validateInfo(result);
        return result;
    }

    public StudentPhoto fromCard(PhotoInfo info, byte[] jpegData) {
        validateInfo(info);
        if (jpegData == null || jpegData.length != info.getLength()) {
            throw new IllegalArgumentException("Độ dài ảnh đọc từ thẻ không khớp metadata.");
        }
        if (jpegData.length < 4
                || (jpegData[0] & 0xFF) != 0xFF
                || (jpegData[1] & 0xFF) != 0xD8
                || (jpegData[jpegData.length - 2] & 0xFF) != 0xFF
                || (jpegData[jpegData.length - 1] & 0xFF) != 0xD9) {
            throw new IllegalArgumentException("Ảnh trong thẻ không có marker JPEG hợp lệ.");
        }
        try {
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(jpegData));
            if (decoded == null
                    || decoded.getWidth() != PHOTO_WIDTH
                    || decoded.getHeight() != PHOTO_HEIGHT) {
                throw new IllegalArgumentException(
                        "Ảnh trong thẻ không đúng kích thước 128 × 192.");
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("Không thể giải mã ảnh đọc từ thẻ.", exception);
        }
        return new StudentPhoto(jpegData, info.getWidth(), info.getHeight());
    }

    private static BufferedImage cropAndResize(BufferedImage source) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalArgumentException("Kích thước ảnh nguồn không hợp lệ.");
        }

        double targetAspect = (double) PHOTO_WIDTH / (double) PHOTO_HEIGHT;
        double sourceAspect = (double) sourceWidth / (double) sourceHeight;
        int cropWidth = sourceWidth;
        int cropHeight = sourceHeight;
        int cropX = 0;
        int cropY = 0;
        if (sourceAspect > targetAspect) {
            cropWidth = Math.max(1, (int) Math.round(sourceHeight * targetAspect));
            cropX = (sourceWidth - cropWidth) / 2;
        } else if (sourceAspect < targetAspect) {
            cropHeight = Math.max(1, (int) Math.round(sourceWidth / targetAspect));
            cropY = (sourceHeight - cropHeight) / 2;
        }

        BufferedImage result = new BufferedImage(
                PHOTO_WIDTH, PHOTO_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, PHOTO_WIDTH, PHOTO_HEIGHT);
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(
                    source,
                    0,
                    0,
                    PHOTO_WIDTH,
                    PHOTO_HEIGHT,
                    cropX,
                    cropY,
                    cropX + cropWidth,
                    cropY + cropHeight,
                    null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static byte[] encodeWithinLimit(BufferedImage image) throws IOException {
        byte[] lastResult = null;
        for (float quality = MAX_JPEG_QUALITY;
                quality >= MIN_JPEG_QUALITY - 0.001F;
                quality -= QUALITY_STEP) {
            lastResult = encodeJpeg(image, quality);
            if (lastResult.length <= MAX_PHOTO_BYTES) {
                return lastResult;
            }
        }
        throw new IllegalArgumentException(
                "Không thể nén ảnh xuống dưới giới hạn 12 KiB.");
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality)
            throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("Không tìm thấy JPEG encoder.");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            if (parameters.canWriteCompressed()) {
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parameters.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }

    private static void validateInfo(PhotoInfo info) {
        if (info == null
                || info.getVersion() != PHOTO_VERSION
                || info.getFormat() != PHOTO_FORMAT_JPEG
                || info.getWidth() != PHOTO_WIDTH
                || info.getHeight() != PHOTO_HEIGHT
                || info.getLength() < 4
                || info.getLength() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Metadata Photo v1 không hợp lệ.");
        }
    }

    /** Parsed metadata returned by GET_PHOTO_INFO. */
    public static final class PhotoInfo {

        private final int version;
        private final int format;
        private final int width;
        private final int height;
        private final int length;

        private PhotoInfo(int version, int format, int width, int height, int length) {
            this.version = version;
            this.format = format;
            this.width = width;
            this.height = height;
            this.length = length;
        }

        public int getVersion() {
            return version;
        }

        public int getFormat() {
            return format;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public int getLength() {
            return length;
        }
    }
}
