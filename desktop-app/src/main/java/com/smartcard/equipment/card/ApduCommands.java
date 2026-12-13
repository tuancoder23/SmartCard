package com.smartcard.equipment.card;

import com.smartcard.equipment.model.StudentPhoto;
import com.smartcard.equipment.service.StudentPhotoService;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import javax.smartcardio.CommandAPDU;

/** Builds only APDUs approved in APDU_PROTOCOL.md. */
public final class ApduCommands {

    private static final int CLA_APP = 0x80;
    private static final int INS_GET_CARD_ID = 0x10;
    private static final int INS_VERIFY_PIN = 0x20;
    private static final int INS_CHANGE_PIN = 0x21;
    private static final int INS_GET_PIN_RETRIES = 0x22;
    private static final int INS_WRITE_PROFILE = 0x40;
    private static final int INS_READ_PROFILE = 0x41;
    private static final int INS_GET_PROFILE_STATUS = 0x42;
    private static final int INS_BEGIN_PHOTO_WRITE = 0x50;
    private static final int INS_WRITE_PHOTO_CHUNK = 0x51;
    private static final int INS_COMMIT_PHOTO = 0x52;
    private static final int INS_GET_PHOTO_INFO = 0x53;
    private static final int INS_READ_PHOTO_CHUNK = 0x54;
    private static final int INS_DELETE_PHOTO = 0x55;
    private static final int INS_GET_RSA_KEY_INFO = 0x60;
    private static final int INS_GET_RSA_PUBLIC_COMPONENT = 0x61;
    private static final int INS_AUTHENTICATE_CHALLENGE = 0x62;
    private static final int PIN_LENGTH = 6;

    public static final int RSA_CHALLENGE_BYTES = 32;
    public static final int RSA_MODULUS_BYTES = 256;
    public static final int RSA_SIGNATURE_BYTES = 256;

    public static final int PHOTO_CHUNK_BYTES = 224;

    private static final byte[] APPLET_AID = new byte[] {
        (byte) 0xF0, (byte) 0x00, (byte) 0x00, (byte) 0x00,
        (byte) 0x01, (byte) 0x01, (byte) 0x00
    };

    private ApduCommands() {
    }

    public static byte[] appletAid() {
        return Arrays.copyOf(APPLET_AID, APPLET_AID.length);
    }

    public static CommandAPDU selectApplet() {
        return selectApplet(APPLET_AID);
    }

    public static CommandAPDU selectApplet(byte[] appletAid) {
        if (appletAid == null || appletAid.length < 5 || appletAid.length > 16) {
            throw new IllegalArgumentException("AID phải có từ 5 đến 16 byte.");
        }
        return new CommandAPDU(0x00, 0xA4, 0x04, 0x00, appletAid);
    }

    public static CommandAPDU getCardId() {
        return new CommandAPDU(CLA_APP, INS_GET_CARD_ID, 0x00, 0x00, 8);
    }

    public static CommandAPDU verifyPin(char[] pin) {
        byte[] data = pinBytes(pin);
        try {
            return new CommandAPDU(CLA_APP, INS_VERIFY_PIN, 0x00, 0x00, data);
        } finally {
            Arrays.fill(data, (byte) 0x00);
        }
    }

    public static CommandAPDU changePin(char[] oldPin, char[] newPin) {
        byte[] oldData = pinBytes(oldPin);
        byte[] newData = null;
        byte[] commandData = new byte[PIN_LENGTH * 2];
        try {
            newData = pinBytes(newPin);
            System.arraycopy(oldData, 0, commandData, 0, PIN_LENGTH);
            System.arraycopy(newData, 0, commandData, PIN_LENGTH, PIN_LENGTH);
            return new CommandAPDU(CLA_APP, INS_CHANGE_PIN, 0x00, 0x00, commandData);
        } finally {
            Arrays.fill(oldData, (byte) 0x00);
            if (newData != null) {
                Arrays.fill(newData, (byte) 0x00);
            }
            Arrays.fill(commandData, (byte) 0x00);
        }
    }

    public static CommandAPDU getPinRetries() {
        return new CommandAPDU(CLA_APP, INS_GET_PIN_RETRIES, 0x00, 0x00, 1);
    }

    public static CommandAPDU writeProfile(byte[] profilePayload) {
        if (profilePayload == null || profilePayload.length < 22
                || profilePayload.length > 123) {
            throw new IllegalArgumentException("Profile v1 phải có từ 22 đến 123 byte.");
        }
        return new CommandAPDU(
                CLA_APP, INS_WRITE_PROFILE, 0x00, 0x00, profilePayload);
    }

    public static CommandAPDU readProfile() {
        // Ne=256 is encoded as short Le=00, matching the verified applet behavior.
        return new CommandAPDU(CLA_APP, INS_READ_PROFILE, 0x00, 0x00, 256);
    }

    public static CommandAPDU getProfileStatus() {
        return new CommandAPDU(CLA_APP, INS_GET_PROFILE_STATUS, 0x00, 0x00, 1);
    }

    public static CommandAPDU beginPhotoWrite(StudentPhoto photo) {
        if (photo == null
                || photo.getWidth() != StudentPhotoService.PHOTO_WIDTH
                || photo.getHeight() != StudentPhotoService.PHOTO_HEIGHT
                || photo.getDataLength() < 4
                || photo.getDataLength() > StudentPhotoService.MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Ảnh không đúng contract Photo v1.");
        }
        byte[] metadata = ByteBuffer.allocate(StudentPhotoService.PHOTO_INFO_BYTES)
                .order(ByteOrder.BIG_ENDIAN)
                .put((byte) StudentPhotoService.PHOTO_VERSION)
                .put((byte) StudentPhotoService.PHOTO_FORMAT_JPEG)
                .putShort((short) photo.getWidth())
                .putShort((short) photo.getHeight())
                .putShort((short) photo.getDataLength())
                .array();
        return new CommandAPDU(
                CLA_APP, INS_BEGIN_PHOTO_WRITE, 0x00, 0x00, metadata);
    }

    public static CommandAPDU writePhotoChunk(
            byte[] jpegData,
            int offset,
            int length) {
        if (jpegData == null
                || offset < 0
                || offset > 0x7FFF
                || length < 1
                || length > PHOTO_CHUNK_BYTES
                || offset + length > jpegData.length) {
            throw new IllegalArgumentException("Chunk ảnh không hợp lệ.");
        }
        byte[] commandData = new byte[length + 2];
        commandData[0] = (byte) (offset >>> 8);
        commandData[1] = (byte) offset;
        System.arraycopy(jpegData, offset, commandData, 2, length);
        return new CommandAPDU(
                CLA_APP, INS_WRITE_PHOTO_CHUNK, 0x00, 0x00, commandData);
    }

    public static CommandAPDU commitPhoto() {
        return new CommandAPDU(CLA_APP, INS_COMMIT_PHOTO, 0x00, 0x00);
    }

    public static CommandAPDU getPhotoInfo() {
        return new CommandAPDU(
                CLA_APP,
                INS_GET_PHOTO_INFO,
                0x00,
                0x00,
                StudentPhotoService.PHOTO_INFO_BYTES);
    }

    public static CommandAPDU readPhotoChunk(int offset, int length) {
        if (offset < 0
                || offset > StudentPhotoService.MAX_PHOTO_BYTES
                || length < 1
                || length > PHOTO_CHUNK_BYTES
                || offset + length > StudentPhotoService.MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Khoảng đọc ảnh không hợp lệ.");
        }
        byte[] commandData = new byte[] {
            (byte) (offset >>> 8),
            (byte) offset,
            (byte) length
        };
        return new CommandAPDU(
                CLA_APP,
                INS_READ_PHOTO_CHUNK,
                0x00,
                0x00,
                commandData,
                length);
    }

    public static CommandAPDU deletePhoto() {
        return new CommandAPDU(CLA_APP, INS_DELETE_PHOTO, 0x00, 0x00);
    }

    public static CommandAPDU getRsaKeyInfo() {
        return new CommandAPDU(CLA_APP, INS_GET_RSA_KEY_INFO, 0x00, 0x00, 6);
    }

    public static CommandAPDU getRsaModulus() {
        return new CommandAPDU(
                CLA_APP,
                INS_GET_RSA_PUBLIC_COMPONENT,
                0x00,
                0x00,
                RSA_MODULUS_BYTES);
    }

    public static CommandAPDU getRsaExponent() {
        return new CommandAPDU(
                CLA_APP,
                INS_GET_RSA_PUBLIC_COMPONENT,
                0x01,
                0x00,
                3);
    }

    public static CommandAPDU authenticateChallenge(byte[] challenge) {
        if (challenge == null || challenge.length != RSA_CHALLENGE_BYTES) {
            throw new IllegalArgumentException("Challenge RSA phải có đúng 32 byte.");
        }
        return new CommandAPDU(
                CLA_APP,
                INS_AUTHENTICATE_CHALLENGE,
                0x00,
                0x00,
                challenge,
                RSA_SIGNATURE_BYTES);
    }

    private static byte[] pinBytes(char[] pin) {
        if (pin == null || pin.length != PIN_LENGTH) {
            throw new IllegalArgumentException("PIN phải có đúng 6 chữ số.");
        }
        byte[] result = new byte[PIN_LENGTH];
        for (int index = 0; index < PIN_LENGTH; index++) {
            char digit = pin[index];
            if (digit < '0' || digit > '9') {
                Arrays.fill(result, (byte) 0x00);
                throw new IllegalArgumentException("PIN phải có đúng 6 chữ số.");
            }
            result[index] = (byte) digit;
        }
        return result;
    }
}
