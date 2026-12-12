package equipmentcard;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;

/** Dependency-free host-side checks for streaming JPEG validation. */
public final class JpegValidatorTest {

    private JpegValidatorTest() {
    }

    public static void main(String[] args) throws Exception {
        byte[] valid = jpeg((short) 128, (short) 192);
        JpegValidator validator = new JpegValidator();
        require(validator.accept(valid, (short) 0, (short) 9), "first chunk");
        require(
            validator.accept(valid, (short) 9, (short) (valid.length - 9)),
            "second chunk"
        );
        require(validator.isComplete(), "valid 128x192 baseline JPEG");

        BufferedImage image = new BufferedImage(
            128,
            192,
            BufferedImage.TYPE_INT_RGB
        );
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", encoded);
        byte[] imageIoJpeg = encoded.toByteArray();
        validator.reset();
        require(
            validator.accept(
                imageIoJpeg,
                (short) 0,
                (short) imageIoJpeg.length
            ) && validator.isComplete(),
            "ImageIO baseline JPEG"
        );

        byte[] wrongWidth = jpeg((short) 127, (short) 192);
        validator.reset();
        require(
            !validator.accept(
                wrongWidth,
                (short) 0,
                (short) wrongWidth.length
            ),
            "wrong SOF width"
        );

        byte[] trailingData = new byte[valid.length + 1];
        System.arraycopy(valid, 0, trailingData, 0, valid.length);
        trailingData[valid.length] = (byte) 0x00;
        validator.reset();
        require(
            !validator.accept(
                trailingData,
                (short) 0,
                (short) trailingData.length
            ),
            "data after EOI"
        );

        System.out.println("JpegValidatorTest: 4 checks passed");
    }

    private static byte[] jpeg(short width, short height) {
        return new byte[] {
            (byte) 0xFF, (byte) 0xD8,
            (byte) 0xFF, (byte) 0xC0,
            (byte) 0x00, (byte) 0x0B,
            (byte) 0x08,
            (byte) (height >>> 8), (byte) height,
            (byte) (width >>> 8), (byte) width,
            (byte) 0x01, (byte) 0x01, (byte) 0x11, (byte) 0x00,
            (byte) 0xFF, (byte) 0xDA,
            (byte) 0x00, (byte) 0x08,
            (byte) 0x01, (byte) 0x01, (byte) 0x00,
            (byte) 0x00, (byte) 0x3F, (byte) 0x00,
            (byte) 0x11, (byte) 0x22,
            (byte) 0xFF, (byte) 0x00,
            (byte) 0x33,
            (byte) 0xFF, (byte) 0xD9
        };
    }

    private static void require(boolean condition, String scenario) {
        if (!condition) {
            throw new AssertionError("Failed: " + scenario);
        }
    }
}
