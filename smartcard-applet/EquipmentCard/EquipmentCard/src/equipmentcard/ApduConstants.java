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

    static final short CARD_ID_LENGTH = (short) 8;
    static final short PIN_RETRIES_LENGTH = (short) 1;
    static final short PROFILE_STATUS_LENGTH = (short) 1;

    static final short SW_SECURITY_STATUS_NOT_SATISFIED = (short) 0x6982;
    static final short SW_AUTH_METHOD_BLOCKED = (short) 0x6983;
    static final short SW_INTEGRITY_CHECK_FAILED = (short) 0x6988;
    static final short SW_REFERENCE_DATA_NOT_FOUND = (short) 0x6A88;
    static final short SW_PIN_FAILED_BASE = (short) 0x63C0;

    private ApduConstants() {
    }
}
