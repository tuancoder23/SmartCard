package equipmentcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.Util;

/** Equipment Card applet entry point and APDU command dispatcher. */
public class equipmentcard extends Applet {

    /* Simulator-only until an issuer/admin authorization contract is approved. */
    private static final boolean DEMO_PERSONALIZATION_MODE = true;

    private final PinManager pinManager;
    private final ProfileStorage profileStorage;
    private final CryptoManager cryptoManager;

    private equipmentcard() {
        pinManager = new PinManager();
        profileStorage = new ProfileStorage();
        cryptoManager = new CryptoManager();
    }

    public static void install(
            byte[] bArray,
            short bOffset,
            byte bLength) {
        equipmentcard applet = new equipmentcard();
        applet.register(
            bArray,
            (short) (bOffset + 1),
            bArray[bOffset]
        );
        applet.pinManager.initializeDefaultPin(bArray, bOffset);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buffer = apdu.getBuffer();
        if (buffer[ISO7816.OFFSET_CLA] != ApduConstants.CLA_APP) {
            ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
        }

        switch (buffer[ISO7816.OFFSET_INS]) {
            case ApduConstants.INS_GET_CARD_ID:
                processGetCardId(apdu, buffer);
                return;
            case ApduConstants.INS_VERIFY_PIN:
                processVerifyPin(apdu, buffer);
                return;
            case ApduConstants.INS_CHANGE_PIN:
                processChangePin(apdu, buffer);
                return;
            case ApduConstants.INS_GET_PIN_RETRIES:
                processGetPinRetries(apdu, buffer);
                return;
            case ApduConstants.INS_WRITE_PROFILE:
                processWriteProfile(apdu, buffer);
                return;
            case ApduConstants.INS_READ_PROFILE:
                processReadProfile(apdu, buffer);
                return;
            case ApduConstants.INS_GET_PROFILE_STATUS:
                processGetProfileStatus(apdu, buffer);
                return;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    public void deselect() {
        pinManager.resetAuthentication();
        cryptoManager.clearTransientBuffers();
    }

    private void processGetCardId(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        ApduUtils.checkMinimumOutgoingLength(
            apdu,
            ApduConstants.CARD_ID_LENGTH
        );

        buffer[0] = (byte) 0x01;
        buffer[1] = (byte) 0x02;
        buffer[2] = (byte) 0x03;
        buffer[3] = (byte) 0x04;
        buffer[4] = (byte) 0x05;
        buffer[5] = (byte) 0x06;
        buffer[6] = (byte) 0x07;
        buffer[7] = (byte) 0x08;

        apdu.setOutgoingLength(ApduConstants.CARD_ID_LENGTH);
        apdu.sendBytes((short) 0, ApduConstants.CARD_ID_LENGTH);
    }

    private void processVerifyPin(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        short dataOffset = ApduUtils.receiveCommandData(
            apdu,
            (short) PinManager.PIN_LENGTH
        );
        pinManager.verify(buffer, dataOffset);
    }

    private void processChangePin(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        short dataOffset = ApduUtils.receiveCommandData(
            apdu,
            PinManager.CHANGE_PIN_DATA_LENGTH
        );
        pinManager.change(buffer, dataOffset);
    }

    private void processGetPinRetries(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        ApduUtils.checkExactOutgoingLength(
            apdu,
            ApduConstants.PIN_RETRIES_LENGTH
        );

        buffer[0] = pinManager.getTriesRemaining();
        apdu.setOutgoingLength(ApduConstants.PIN_RETRIES_LENGTH);
        apdu.sendBytes((short) 0, ApduConstants.PIN_RETRIES_LENGTH);
    }

    private void processWriteProfile(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        if (!DEMO_PERSONALIZATION_MODE) {
            ISOException.throwIt(
                ApduConstants.SW_SECURITY_STATUS_NOT_SATISFIED
            );
        }

        short profileOffset = ApduUtils.receiveVariableCommandData(
            apdu,
            ProfileCodec.MIN_PROFILE_LENGTH,
            ProfileCodec.MAX_PROFILE_LENGTH
        );
        short profileLength = apdu.getIncomingLength();
        if (!ProfileCodec.isValid(buffer, profileOffset, profileLength)) {
            Util.arrayFillNonAtomic(
                buffer,
                profileOffset,
                profileLength,
                (byte) 0x00
            );
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        cryptoManager.encryptAndStore(
            buffer,
            profileOffset,
            profileLength,
            profileStorage
        );
    }

    private void processReadProfile(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        if (!pinManager.isValidated()) {
            ISOException.throwIt(
                ApduConstants.SW_SECURITY_STATUS_NOT_SATISFIED
            );
        }
        if (!profileStorage.isValid()) {
            ISOException.throwIt(ApduConstants.SW_REFERENCE_DATA_NOT_FOUND);
        }

        ApduUtils.checkMinimumOutgoingLength(
            apdu,
            profileStorage.getPlaintextLength()
        );

        short plaintextLength;
        try {
            plaintextLength = cryptoManager.decryptAndValidate(
                profileStorage
            );
        } catch (ISOException exception) {
            pinManager.resetAuthentication();
            throw exception;
        }

        pinManager.resetAuthentication();
        cryptoManager.sendPlaintext(apdu, plaintextLength);
    }

    private void processGetProfileStatus(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        ApduUtils.checkExactOutgoingLength(
            apdu,
            ApduConstants.PROFILE_STATUS_LENGTH
        );

        buffer[0] = profileStorage.isValid() ? (byte) 0x01 : (byte) 0x00;
        apdu.setOutgoingLength(ApduConstants.PROFILE_STATUS_LENGTH);
        apdu.sendBytes((short) 0, ApduConstants.PROFILE_STATUS_LENGTH);
    }
}
