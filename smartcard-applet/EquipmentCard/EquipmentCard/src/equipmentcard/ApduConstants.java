package equipmentcard;

/** Protocol values shared by the applet command handlers. */
final class ApduConstants {

    static final byte CLA_APP = (byte) 0x80;

    static final byte INS_GET_CARD_ID = (byte) 0x10;
    static final byte INS_VERIFY_PIN = (byte) 0x20;
    static final byte INS_CHANGE_PIN = (byte) 0x21;
    static final byte INS_GET_PIN_RETRIES = (byte) 0x22;
    static final byte INS_WRITE_PROFILE = (byte) 0x40;
    static final byte INS_READ_PROFILE = (byte) 0x41;
    static final byte INS_GET_PROFILE_STATUS = (byte) 0x42;
    static final byte INS_BEGIN_PHOTO_WRITE = (byte) 0x50;
    static final byte INS_WRITE_PHOTO_CHUNK = (byte) 0x51;
    static final byte INS_COMMIT_PHOTO = (byte) 0x52;
    static final byte INS_GET_PHOTO_INFO = (byte) 0x53;
    static final byte INS_READ_PHOTO_CHUNK = (byte) 0x54;
    static final byte INS_DELETE_PHOTO = (byte) 0x55;
    static final byte INS_GET_RSA_KEY_INFO = (byte) 0x60;
    static final byte INS_GET_RSA_PUBLIC_COMPONENT = (byte) 0x61;
    static final byte INS_AUTHENTICATE_CHALLENGE = (byte) 0x62;

    static final short CARD_ID_LENGTH = (short) 8;
    static final short PIN_RETRIES_LENGTH = (short) 1;
    static final short PROFILE_STATUS_LENGTH = (short) 1;
    static final short PHOTO_INFO_LENGTH = (short) 8;
    static final short RSA_KEY_INFO_LENGTH = (short) 6;
    static final short RSA_CHALLENGE_LENGTH = (short) 32;
    static final short RSA_SIGNATURE_LENGTH = (short) 256;

    static final short SW_SECURITY_STATUS_NOT_SATISFIED = (short) 0x6982;
    static final short SW_AUTH_METHOD_BLOCKED = (short) 0x6983;
    static final short SW_INTEGRITY_CHECK_FAILED = (short) 0x6988;
    static final short SW_REFERENCE_DATA_NOT_FOUND = (short) 0x6A88;
    static final short SW_PIN_FAILED_BASE = (short) 0x63C0;

    private ApduConstants() {
    }
}
