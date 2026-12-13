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
    private final PhotoStorage photoStorage;
    private final PhotoCryptoManager photoCryptoManager;
    private final JpegValidator jpegValidator;
    private final RsaAuthenticationManager rsaAuthenticationManager;

    private equipmentcard() {
        pinManager = new PinManager();
        profileStorage = new ProfileStorage();
        cryptoManager = new CryptoManager();
        photoStorage = new PhotoStorage();
        photoCryptoManager = new PhotoCryptoManager();
        jpegValidator = new JpegValidator();
        rsaAuthenticationManager = new RsaAuthenticationManager();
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
            case ApduConstants.INS_BEGIN_PHOTO_WRITE:
                processBeginPhotoWrite(apdu, buffer);
                return;
            case ApduConstants.INS_WRITE_PHOTO_CHUNK:
                processWritePhotoChunk(apdu, buffer);
                return;
            case ApduConstants.INS_COMMIT_PHOTO:
                processCommitPhoto(apdu, buffer);
                return;
            case ApduConstants.INS_GET_PHOTO_INFO:
                processGetPhotoInfo(apdu, buffer);
                return;
            case ApduConstants.INS_READ_PHOTO_CHUNK:
                processReadPhotoChunk(apdu, buffer);
                return;
            case ApduConstants.INS_DELETE_PHOTO:
                processDeletePhoto(apdu, buffer);
                return;
            case ApduConstants.INS_GET_RSA_KEY_INFO:
                processGetRsaKeyInfo(apdu, buffer);
                return;
            case ApduConstants.INS_GET_RSA_PUBLIC_COMPONENT:
                processGetRsaPublicComponent(apdu, buffer);
                return;
            case ApduConstants.INS_AUTHENTICATE_CHALLENGE:
                processAuthenticateChallenge(apdu, buffer);
                return;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    public void deselect() {
        pinManager.resetAuthentication();
        cryptoManager.clearTransientBuffers();
        photoCryptoManager.resetSession();
        rsaAuthenticationManager.clearTransientState();
    }

    private void processGetCardId(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        ApduUtils.checkMinimumOutgoingLength(
            apdu,
            ApduConstants.CARD_ID_LENGTH
        );

        rsaAuthenticationManager.copyCardId(buffer, (short) 0);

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
            photoCryptoManager.invalidateSession();
            throw exception;
        }

        pinManager.resetAuthentication();
        photoCryptoManager.invalidateSession();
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

    private void processBeginPhotoWrite(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        requireDemoPersonalization();
        short dataOffset = ApduUtils.receiveCommandData(
            apdu,
            ApduConstants.PHOTO_INFO_LENGTH
        );
        byte version = buffer[dataOffset];
        byte format = buffer[(short) (dataOffset + 1)];
        short width = Util.getShort(buffer, (short) (dataOffset + 2));
        short height = Util.getShort(buffer, (short) (dataOffset + 4));
        short plaintextLength = Util.getShort(
            buffer,
            (short) (dataOffset + 6)
        );
        if (version != PhotoCryptoManager.PHOTO_VERSION ||
            format != PhotoCryptoManager.PHOTO_FORMAT_JPEG ||
            width != PhotoCryptoManager.PHOTO_WIDTH ||
            height != PhotoCryptoManager.PHOTO_HEIGHT ||
            plaintextLength < (short) 4 ||
            plaintextLength > PhotoCryptoManager.MAX_PHOTO_LENGTH) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }
        jpegValidator.reset();
        photoCryptoManager.begin(
            photoStorage,
            format,
            width,
            height,
            plaintextLength
        );
    }

    private void processWritePhotoChunk(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        requireDemoPersonalization();
        short dataOffset = ApduUtils.receiveVariableCommandData(
            apdu,
            (short) 3,
            (short) (PhotoCryptoManager.MAX_CHUNK_LENGTH + 2)
        );
        if (!photoStorage.isWriteInProgress()) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        short offset = Util.getShort(buffer, dataOffset);
        short chunkOffset = (short) (dataOffset + 2);
        short chunkLength = (short) (apdu.getIncomingLength() - 2);
        short newLength = (short) (offset + chunkLength);
        if (offset < (short) 0 ||
            offset != photoStorage.getReceivedPlaintextLength() ||
            chunkLength < (short) 1 ||
            chunkLength > PhotoCryptoManager.MAX_CHUNK_LENGTH ||
            newLength < offset ||
            newLength > photoStorage.getPlaintextLength()) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        boolean firstChunk = offset == (short) 0;
        boolean finalChunk = newLength == photoStorage.getPlaintextLength();
        if ((!finalChunk &&
                (short) (chunkLength % PhotoCryptoManager.AES_BLOCK_LENGTH)
                    != (short) 0) ||
            (firstChunk &&
                (chunkLength < (short) 2 ||
                 buffer[chunkOffset] != (byte) 0xFF ||
                 buffer[(short) (chunkOffset + 1)] != (byte) 0xD8)) ||
            (finalChunk &&
                (chunkLength < (short) 2 ||
                 buffer[(short) (chunkOffset + chunkLength - 2)]
                    != (byte) 0xFF ||
                 buffer[(short) (chunkOffset + chunkLength - 1)]
                    != (byte) 0xD9))) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        if (!jpegValidator.accept(buffer, chunkOffset, chunkLength)) {
            photoStorage.invalidate();
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        photoCryptoManager.appendChunk(
            photoStorage,
            buffer,
            chunkOffset,
            chunkLength
        );
    }

    private void processCommitPhoto(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        requireDemoPersonalization();
        ApduUtils.checkNoCommandData(apdu);
        if (!photoStorage.isWriteInProgress() ||
            photoStorage.getReceivedPlaintextLength() !=
                photoStorage.getPlaintextLength() ||
            photoStorage.getCiphertextLength() <= (short) 0 ||
            !jpegValidator.isComplete()) {
            photoStorage.invalidate();
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }
        photoCryptoManager.commit(photoStorage);
    }

    private void processGetPhotoInfo(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        if (!pinManager.isValidated()) {
            ISOException.throwIt(
                ApduConstants.SW_SECURITY_STATUS_NOT_SATISFIED
            );
        }
        if (!photoStorage.isValid()) {
            ISOException.throwIt(ApduConstants.SW_REFERENCE_DATA_NOT_FOUND);
        }
        ApduUtils.checkExactOutgoingLength(
            apdu,
            ApduConstants.PHOTO_INFO_LENGTH
        );
        try {
            photoCryptoManager.ensureIntegrity(photoStorage);
        } catch (ISOException exception) {
            pinManager.resetAuthentication();
            throw exception;
        }

        buffer[0] = PhotoCryptoManager.PHOTO_VERSION;
        buffer[1] = photoStorage.getFormat();
        Util.setShort(buffer, (short) 2, photoStorage.getWidth());
        Util.setShort(buffer, (short) 4, photoStorage.getHeight());
        Util.setShort(
            buffer,
            (short) 6,
            photoStorage.getPlaintextLength()
        );
        apdu.setOutgoingLength(ApduConstants.PHOTO_INFO_LENGTH);
        apdu.sendBytes((short) 0, ApduConstants.PHOTO_INFO_LENGTH);
    }

    private void processReadPhotoChunk(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        short dataOffset = ApduUtils.receiveCommandData(apdu, (short) 3);
        if (!pinManager.isValidated()) {
            ISOException.throwIt(
                ApduConstants.SW_SECURITY_STATUS_NOT_SATISFIED
            );
        }
        if (!photoStorage.isValid()) {
            ISOException.throwIt(ApduConstants.SW_REFERENCE_DATA_NOT_FOUND);
        }

        short offset = Util.getShort(buffer, dataOffset);
        short requestedLength = (short) (
            buffer[(short) (dataOffset + 2)] & 0x00FF
        );
        short endOffset = (short) (offset + requestedLength);
        boolean finalChunk = endOffset == photoStorage.getPlaintextLength();
        if (offset < (short) 0 ||
            (short) (offset % PhotoCryptoManager.AES_BLOCK_LENGTH)
                != (short) 0 ||
            requestedLength < (short) 1 ||
            requestedLength > PhotoCryptoManager.MAX_CHUNK_LENGTH ||
            endOffset < offset ||
            endOffset > photoStorage.getPlaintextLength() ||
            (!finalChunk &&
                (short) (requestedLength %
                    PhotoCryptoManager.AES_BLOCK_LENGTH) != (short) 0)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }
        ApduUtils.checkExactOutgoingLength(apdu, requestedLength);

        short plaintextLength;
        try {
            plaintextLength = photoCryptoManager.decryptChunk(
                photoStorage,
                offset,
                requestedLength
            );
        } catch (ISOException exception) {
            pinManager.resetAuthentication();
            throw exception;
        }
        photoCryptoManager.sendPlaintext(apdu, plaintextLength);
    }

    private void processDeletePhoto(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        requireDemoPersonalization();
        ApduUtils.checkNoCommandData(apdu);
        photoStorage.invalidate();
        photoCryptoManager.invalidateSession();
    }

    private void processGetRsaKeyInfo(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        ApduUtils.checkNoCommandData(apdu);
        requireRsaKey();
        ApduUtils.checkExactOutgoingLength(
            apdu,
            ApduConstants.RSA_KEY_INFO_LENGTH
        );

        buffer[0] = RsaAuthenticationManager.PROTOCOL_VERSION;
        buffer[1] = RsaAuthenticationManager.KEY_ALGORITHM_RSA;
        buffer[2] = RsaAuthenticationManager.SIGNATURE_ALGORITHM_SHA256_RSA_PKCS1;
        Util.setShort(buffer, (short) 3, RsaAuthenticationManager.KEY_SIZE_BITS);
        buffer[5] = (byte) RsaAuthenticationManager.EXPONENT_LENGTH;
        apdu.setOutgoingLength(ApduConstants.RSA_KEY_INFO_LENGTH);
        apdu.sendBytes((short) 0, ApduConstants.RSA_KEY_INFO_LENGTH);
    }

    private void processGetRsaPublicComponent(APDU apdu, byte[] buffer) {
        if (buffer[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        byte component = buffer[ISO7816.OFFSET_P1];
        if (component != RsaAuthenticationManager.COMPONENT_MODULUS &&
            component != RsaAuthenticationManager.COMPONENT_EXPONENT) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        ApduUtils.checkNoCommandData(apdu);
        requireRsaKey();

        short componentLength = rsaAuthenticationManager.getPublicComponent(
            component,
            buffer,
            (short) 0
        );
        if ((component == RsaAuthenticationManager.COMPONENT_MODULUS &&
                componentLength != RsaAuthenticationManager.MODULUS_LENGTH) ||
            (component == RsaAuthenticationManager.COMPONENT_EXPONENT &&
                componentLength != RsaAuthenticationManager.EXPONENT_LENGTH)) {
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }
        ApduUtils.checkExactOutgoingLength(apdu, componentLength);
        apdu.setOutgoingLength(componentLength);
        apdu.sendBytes((short) 0, componentLength);
    }

    private void processAuthenticateChallenge(APDU apdu, byte[] buffer) {
        ApduUtils.checkP1P2(buffer);
        short challengeOffset = ApduUtils.receiveCommandData(
            apdu,
            ApduConstants.RSA_CHALLENGE_LENGTH
        );
        requireRsaKey();
        ApduUtils.checkExactOutgoingLength(
            apdu,
            ApduConstants.RSA_SIGNATURE_LENGTH
        );

        short signatureLength = rsaAuthenticationManager.signChallenge(
            buffer,
            challengeOffset,
            buffer,
            (short) 0
        );
        if (signatureLength != ApduConstants.RSA_SIGNATURE_LENGTH) {
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }
        apdu.setOutgoingLength(signatureLength);
        apdu.sendBytes((short) 0, signatureLength);
    }

    private void requireRsaKey() {
        if (!rsaAuthenticationManager.isInitialized()) {
            ISOException.throwIt(ApduConstants.SW_REFERENCE_DATA_NOT_FOUND);
        }
    }

    private void requireDemoPersonalization() {
        if (!DEMO_PERSONALIZATION_MODE) {
            ISOException.throwIt(
                ApduConstants.SW_SECURITY_STATUS_NOT_SATISFIED
            );
        }
    }
}
