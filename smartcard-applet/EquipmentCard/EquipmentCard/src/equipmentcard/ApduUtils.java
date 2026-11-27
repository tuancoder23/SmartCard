package equipmentcard;

import javacard.framework.APDU;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;

/** Short-APDU validation and receive helpers used by all commands. */
final class ApduUtils {

    private ApduUtils() {
    }

    static void checkP1P2(byte[] buffer) {
        if (buffer[ISO7816.OFFSET_P1] != (byte) 0x00 ||
            buffer[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
    }

    static void checkNoCommandData(APDU apdu) {
        short receivedLength = apdu.setIncomingAndReceive();
        if (apdu.getIncomingLength() != (short) 0 ||
            receivedLength != (short) 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
    }

    static short receiveCommandData(APDU apdu, short expectedLength) {
        return receiveVariableCommandData(
            apdu,
            expectedLength,
            expectedLength
        );
    }

    static short receiveVariableCommandData(
            APDU apdu,
            short minimumLength,
            short maximumLength) {
        short receivedLength = apdu.setIncomingAndReceive();
        short incomingLength = apdu.getIncomingLength();
        if (incomingLength < minimumLength ||
            incomingLength > maximumLength) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short dataOffset = apdu.getOffsetCdata();
        short totalLength = receivedLength;
        while (totalLength < incomingLength) {
            receivedLength = apdu.receiveBytes(
                (short) (dataOffset + totalLength)
            );
            if (receivedLength <= (short) 0) {
                ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
            }
            totalLength = (short) (totalLength + receivedLength);
        }

        if (totalLength != incomingLength) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        return dataOffset;
    }

    static void checkExactOutgoingLength(APDU apdu, short length) {
        if (apdu.setOutgoing() != length) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
    }

    static void checkMinimumOutgoingLength(APDU apdu, short length) {
        short expectedLength = apdu.setOutgoing();
        if (expectedLength != (short) 0 && expectedLength < length) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
    }
}
