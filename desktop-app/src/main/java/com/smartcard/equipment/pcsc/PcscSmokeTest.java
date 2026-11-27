package com.smartcard.equipment.pcsc;

import java.util.List;
import javax.smartcardio.Card;
import javax.smartcardio.CardChannel;
import javax.smartcardio.CardException;
import javax.smartcardio.CardTerminal;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javax.smartcardio.TerminalFactory;

/** One-shot PC/SC smoke test for the Equipment Card applet. */
public final class PcscSmokeTest {

    private static final int SW_SUCCESS = 0x9000;
    private static final int CLA_EQUIPMENT_CARD = 0x80;
    private static final int INS_GET_CARD_ID = 0x10;
    private static final int CARD_ID_LENGTH = 8;

    private PcscSmokeTest() {
    }

    public static void main(String[] args) {
        try {
            List<CardTerminal> terminals = TerminalFactory.getDefault().terminals().list();
            printTerminals(terminals);

            if (args.length == 0) {
                System.out.println("No AID supplied; terminal discovery only.");
                System.out.println("Run again with the approved applet AID in hexadecimal.");
                return;
            }
            if (args.length != 1) {
                throw new IllegalArgumentException("Expected zero arguments or one applet AID.");
            }

            byte[] appletAid = parseAid(args[0]);
            CardTerminal terminal = firstTerminalWithCard(terminals);
            runAppletCheck(terminal, appletAid);
        } catch (IllegalArgumentException exception) {
            System.err.println("Input error: " + exception.getMessage());
            System.exit(2);
        } catch (CardException exception) {
            System.err.println("PC/SC error: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static void printTerminals(List<CardTerminal> terminals) throws CardException {
        System.out.println("PC/SC terminals: " + terminals.size());
        for (CardTerminal terminal : terminals) {
            System.out.printf("- %s (card present: %s)%n", terminal.getName(), terminal.isCardPresent());
        }
    }

    private static CardTerminal firstTerminalWithCard(List<CardTerminal> terminals) throws CardException {
        for (CardTerminal terminal : terminals) {
            if (terminal.isCardPresent()) {
                return terminal;
            }
        }
        throw new CardException("No terminal with a card present was found.");
    }

    private static void runAppletCheck(CardTerminal terminal, byte[] appletAid) throws CardException {
        Card card = terminal.connect("*");
        try {
            System.out.println("Connected terminal: " + terminal.getName());
            System.out.println("ATR: " + toHex(card.getATR().getBytes()));

            CardChannel channel = card.getBasicChannel();
            ResponseAPDU selectResponse = channel.transmit(
                    new CommandAPDU(0x00, 0xA4, 0x04, 0x00, appletAid));
            printResponse("SELECT", selectResponse);
            requireSuccess("SELECT", selectResponse);

            ResponseAPDU cardIdResponse = channel.transmit(
                    new CommandAPDU(CLA_EQUIPMENT_CARD, INS_GET_CARD_ID, 0x00, 0x00, CARD_ID_LENGTH));
            printResponse("GET_CARD_ID", cardIdResponse);
            requireSuccess("GET_CARD_ID", cardIdResponse);

            if (cardIdResponse.getData().length != CARD_ID_LENGTH) {
                throw new CardException(
                        "GET_CARD_ID returned " + cardIdResponse.getData().length
                                + " bytes; expected " + CARD_ID_LENGTH + ".");
            }

            System.out.println("Card ID: " + toHex(cardIdResponse.getData()));
        } finally {
            card.disconnect(false);
        }
    }

    private static byte[] parseAid(String value) {
        String normalized = value.replace(" ", "").replace(":", "").replace("-", "");
        if (normalized.length() < 10 || normalized.length() > 32 || (normalized.length() & 1) != 0) {
            throw new IllegalArgumentException("Applet AID must contain 5 to 16 hexadecimal bytes.");
        }

        byte[] result = new byte[normalized.length() / 2];
        for (int index = 0; index < normalized.length(); index += 2) {
            int high = Character.digit(normalized.charAt(index), 16);
            int low = Character.digit(normalized.charAt(index + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Applet AID contains non-hexadecimal characters.");
            }
            result[index / 2] = (byte) ((high << 4) | low);
        }
        return result;
    }

    private static void printResponse(String operation, ResponseAPDU response) {
        System.out.printf(
                "%s <= %s%n",
                operation,
                toHex(response.getBytes()));
    }

    private static void requireSuccess(String operation, ResponseAPDU response) throws CardException {
        if (response.getSW() != SW_SUCCESS) {
            throw new CardException(
                    operation + " failed with SW=" + String.format("%04X", response.getSW()));
        }
    }

    private static String toHex(byte[] bytes) {
        final char[] digits = "0123456789ABCDEF".toCharArray();
        char[] output = new char[bytes.length * 2];
        for (int index = 0; index < bytes.length; index++) {
            int value = bytes[index] & 0xFF;
            output[index * 2] = digits[value >>> 4];
            output[index * 2 + 1] = digits[value & 0x0F];
        }
        return new String(output);
    }
}

