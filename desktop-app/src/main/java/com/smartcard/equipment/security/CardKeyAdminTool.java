package com.smartcard.equipment.security;

import com.smartcard.equipment.card.CardService;
import com.smartcard.equipment.database.CardKeyRepository;
import java.util.List;

/** Restricted issuance CLI; run only with dedicated MySQL enrollment credentials. */
public final class CardKeyAdminTool {

    private CardKeyAdminTool() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            printUsage();
            return;
        }
        CardKeyRepository repository = new CardKeyRepository();
        if ("revoke".equalsIgnoreCase(args[0])) {
            if (args.length != 2) {
                printUsage();
                return;
            }
            byte[] fingerprint = decodeHex(args[1], 32);
            repository.revoke(fingerprint);
            System.out.println("RSA key đã được thu hồi.");
            return;
        }
        if (!"enroll".equalsIgnoreCase(args[0]) || args.length != 2) {
            printUsage();
            return;
        }

        try (CardService cardService = new CardService()) {
            List<String> readers = cardService.listReaders();
            if (!readers.contains(args[1])) {
                throw new IllegalArgumentException(
                        "Reader không tồn tại. Reader hiện có: " + readers);
            }
            cardService.connect(args[1]);
            RsaCardAuthenticationService authentication =
                    new RsaCardAuthenticationService(repository);
            RsaCardIdentity identity = authentication.readIdentity(cardService);
            repository.enroll(identity);
            System.out.println(
                    "Đã phát hành RSA key. Fingerprint SHA-256: "
                            + identity.getFingerprintHex());
        }
    }

    private static byte[] decodeHex(String value, int expectedBytes) {
        String normalized = value.replace(":", "").replace(" ", "");
        if (normalized.length() != expectedBytes * 2) {
            throw new IllegalArgumentException(
                    "Fingerprint phải có đúng " + expectedBytes + " byte hex.");
        }
        byte[] result = new byte[expectedBytes];
        for (int index = 0; index < result.length; index++) {
            int high = Character.digit(normalized.charAt(index * 2), 16);
            int low = Character.digit(normalized.charAt(index * 2 + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Fingerprint chứa ký tự hex sai.");
            }
            result[index] = (byte) ((high << 4) | low);
        }
        return result;
    }

    private static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  enroll <exact-reader-name>");
        System.out.println("  revoke <sha256-fingerprint-hex>");
    }
}
