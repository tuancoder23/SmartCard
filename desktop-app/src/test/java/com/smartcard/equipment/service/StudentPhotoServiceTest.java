package com.smartcard.equipment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcard.equipment.model.StudentPhoto;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StudentPhotoServiceTest {

    @TempDir
    Path temporaryDirectory;

    private final StudentPhotoService service = new StudentPhotoService();

    @Test
    void cropsAndCompressesPortraitToPhotoV1() throws Exception {
        BufferedImage source = new BufferedImage(256, 384, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = source.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, 256, 384);
            graphics.setColor(new Color(30, 80, 120));
            graphics.fillOval(48, 60, 160, 220);
        } finally {
            graphics.dispose();
        }
        Path input = temporaryDirectory.resolve("portrait.png");
        ImageIO.write(source, "png", input.toFile());

        StudentPhoto photo = service.prepare(input);

        assertEquals(128, photo.getWidth());
        assertEquals(192, photo.getHeight());
        assertTrue(photo.getDataLength() <= StudentPhotoService.MAX_PHOTO_BYTES);
        byte[] jpeg = photo.getJpegData();
        assertEquals(0xFF, jpeg[0] & 0xFF);
        assertEquals(0xD8, jpeg[1] & 0xFF);
        assertEquals(0xFF, jpeg[jpeg.length - 2] & 0xFF);
        assertEquals(0xD9, jpeg[jpeg.length - 1] & 0xFF);
    }

    @Test
    void validatesMetadataAndCardJpeg() throws Exception {
        BufferedImage source = new BufferedImage(128, 192, BufferedImage.TYPE_INT_RGB);
        Path input = temporaryDirectory.resolve("portrait.jpg");
        ImageIO.write(source, "jpg", input.toFile());
        StudentPhoto prepared = service.prepare(input);
        byte[] metadata = ByteBuffer.allocate(8)
                .order(ByteOrder.BIG_ENDIAN)
                .put((byte) 0x01)
                .put((byte) 0x01)
                .putShort((short) 128)
                .putShort((short) 192)
                .putShort((short) prepared.getDataLength())
                .array();

        StudentPhotoService.PhotoInfo info = service.decodeInfo(metadata);
        StudentPhoto restored = service.fromCard(info, prepared.getJpegData());

        assertEquals(prepared.getDataLength(), restored.getDataLength());
    }
}
