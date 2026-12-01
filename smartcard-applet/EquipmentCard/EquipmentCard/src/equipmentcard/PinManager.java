package equipmentcard;

import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.OwnerPIN;
import javacard.framework.Util;

/** Owns the PIN value, retry counter and validation lifecycle. */
final class PinManager {

    static final byte PIN_LENGTH = (byte) 6;
    static final short CHANGE_PIN_DATA_LENGTH = (short) 12;

    private static final byte PIN_TRY_LIMIT = (byte) 3;
    private final OwnerPIN ownerPin;

    PinManager() {
        ownerPin = new OwnerPIN(PIN_TRY_LIMIT, PIN_LENGTH);
    }

    void initializeDefaultPin(byte[] buffer, short offset) {
        buffer[offset] = (byte) 0x31;
        buffer[(short) (offset + 1)] = (byte) 0x32;
        buffer[(short) (offset + 2)] = (byte) 0x33;
        buffer[(short) (offset + 3)] = (byte) 0x34;
        buffer[(short) (offset + 4)] = (byte) 0x35;
        buffer[(short) (offset + 5)] = (byte) 0x36;

        ownerPin.update(buffer, offset, PIN_LENGTH);
        Util.arrayFillNonAtomic(buffer, offset, PIN_LENGTH, (byte) 0x00);
    }

    void verify(byte[] buffer, short offset) {
        if (!isAsciiPin(buffer, offset)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        checkNotBlocked();
        if (!ownerPin.check(buffer, offset, PIN_LENGTH)) {
            throwPinFailure();
        }
    }

    void change(byte[] buffer, short oldPinOffset) {
        short newPinOffset = (short) (oldPinOffset + PIN_LENGTH);
        if (!isAsciiPin(buffer, oldPinOffset) ||
            !isAsciiPin(buffer, newPinOffset)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        checkNotBlocked();
        if (!ownerPin.check(buffer, oldPinOffset, PIN_LENGTH)) {
            throwPinFailure();
        }
        ownerPin.update(buffer, newPinOffset, PIN_LENGTH);
    }

    byte getTriesRemaining() {
        return ownerPin.getTriesRemaining();
    }

    boolean isValidated() {
        return ownerPin.isValidated();
    }

    void resetAuthentication() {
        ownerPin.reset();
    }

    private static boolean isAsciiPin(byte[] buffer, short offset) {
        short endOffset = (short) (offset + PIN_LENGTH);
        while (offset < endOffset) {
            byte value = buffer[offset++];
            if (value < (byte) 0x30 || value > (byte) 0x39) {
                return false;
            }
        }
        return true;
    }

    private void checkNotBlocked() {
        if (ownerPin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(ApduConstants.SW_AUTH_METHOD_BLOCKED);
        }
    }

    private void throwPinFailure() {
        byte triesRemaining = ownerPin.getTriesRemaining();
        if (triesRemaining == (byte) 0) {
            ISOException.throwIt(ApduConstants.SW_AUTH_METHOD_BLOCKED);
        }
        ISOException.throwIt(
            (short) (ApduConstants.SW_PIN_FAILED_BASE |
                     (short) (triesRemaining & (byte) 0x0F))
        );
    }
}
