package equipmentcard;

/** Dependency-free host-side regression checks for Profile v1 validation. */
public final class ProfileCodecTest {

    private static final byte[] VALID_PROFILE = new byte[] {
        (byte) 0x01,
        (byte) 0x07,
        (byte) 0x53, (byte) 0x56, (byte) 0x30, (byte) 0x30, (byte) 0x31,
        (byte) 0x32, (byte) 0x33,
        (byte) 0x10,
        (byte) 0x4E, (byte) 0x67, (byte) 0x75, (byte) 0x79,
        (byte) 0xE1, (byte) 0xBB, (byte) 0x85,
        (byte) 0x6E, (byte) 0x20, (byte) 0x56,
        (byte) 0xC4, (byte) 0x83,
        (byte) 0x6E, (byte) 0x20, (byte) 0x41, (byte) 0x6E,
        (byte) 0x08,
        (byte) 0x32, (byte) 0x30, (byte) 0x30, (byte) 0x34,
        (byte) 0x30, (byte) 0x31, (byte) 0x31, (byte) 0x35,
        (byte) 0x08,
        (byte) 0x43, (byte) 0x4E, (byte) 0x54, (byte) 0x54,
        (byte) 0x2D, (byte) 0x4B, (byte) 0x34, (byte) 0x36
    };

    private ProfileCodecTest() {
    }

    public static void main(String[] args) {
        require(
            ProfileCodec.isValid(
                VALID_PROFILE,
                (short) 0,
                (short) VALID_PROFILE.length
            ),
            "valid Vietnamese UTF-8 profile"
        );

        byte[] invalidUtf8 = copyOfValidProfile();
        invalidUtf8[14] = (byte) 0xC0;
        require(
            !ProfileCodec.isValid(
                invalidUtf8,
                (short) 0,
                (short) invalidUtf8.length
            ),
            "overlong UTF-8 lead byte"
        );

        byte[] invalidDate = copyOfValidProfile();
        invalidDate[31] = (byte) 0x30;
        invalidDate[32] = (byte) 0x32;
        invalidDate[33] = (byte) 0x33;
        invalidDate[34] = (byte) 0x30;
        require(
            !ProfileCodec.isValid(
                invalidDate,
                (short) 0,
                (short) invalidDate.length
            ),
            "February 30"
        );

        byte[] trailingData = new byte[VALID_PROFILE.length + 1];
        System.arraycopy(
            VALID_PROFILE,
            0,
            trailingData,
            0,
            VALID_PROFILE.length
        );
        trailingData[VALID_PROFILE.length] = (byte) 0x41;
        require(
            !ProfileCodec.isValid(
                trailingData,
                (short) 0,
                (short) trailingData.length
            ),
            "trailing data"
        );

        require(
            !ProfileCodec.isValid(
                VALID_PROFILE,
                (short) 0,
                (short) (ProfileCodec.MIN_PROFILE_LENGTH - 1)
            ),
            "profile shorter than minimum"
        );

        byte[] invalidStudentId = copyOfValidProfile();
        invalidStudentId[2] = (byte) 0x53;
        invalidStudentId[3] = (byte) 0x54;
        require(
            !ProfileCodec.isValid(
                invalidStudentId,
                (short) 0,
                (short) invalidStudentId.length
            ),
            "student ID institution format"
        );

        System.out.println("ProfileCodecTest: 6 checks passed");
    }

    private static byte[] copyOfValidProfile() {
        byte[] copy = new byte[VALID_PROFILE.length];
        System.arraycopy(VALID_PROFILE, 0, copy, 0, VALID_PROFILE.length);
        return copy;
    }

    private static void require(boolean condition, String scenario) {
        if (!condition) {
            throw new AssertionError("Failed: " + scenario);
        }
    }
}
