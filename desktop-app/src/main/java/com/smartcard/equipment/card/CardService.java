package com.smartcard.equipment.card;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.smartcardio.Card;
import javax.smartcardio.CardChannel;
import javax.smartcardio.CardException;
import javax.smartcardio.CardTerminal;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javax.smartcardio.TerminalFactory;

/** Owns one PC/SC connection and serializes SELECT/transmit/disconnect. */
public final class CardService implements CardTransport, AutoCloseable {

    private final byte[] appletAid;
    private Card card;
    private CardChannel channel;
    private String connectedReader;

    public CardService() {
        this(ApduCommands.appletAid());
    }

    public CardService(byte[] appletAid) {
        if (appletAid == null || appletAid.length < 5 || appletAid.length > 16) {
            throw new IllegalArgumentException("AID phải có từ 5 đến 16 byte.");
        }
        this.appletAid = Arrays.copyOf(appletAid, appletAid.length);
    }

    public synchronized List<String> listReaders() throws CardOperationException {
        try {
            List<CardTerminal> terminals = TerminalFactory.getDefault()
                    .terminals()
                    .list();
            List<String> result = new ArrayList<>(terminals.size());
            for (CardTerminal terminal : terminals) {
                result.add(terminal.getName());
            }
            Collections.sort(result);
            return result;
        } catch (CardException exception) {
            throw CardOperationException.transport(
                    "Không thể liệt kê PC/SC reader.", exception);
        }
    }

    public synchronized String connect(String readerName) throws CardOperationException {
        if (readerName == null || readerName.trim().isEmpty()) {
            throw CardOperationException.state("Hãy chọn một PC/SC reader.");
        }
        disconnectIfConnected();

        CardTerminal terminal = findTerminal(readerName);
        Card candidate = null;
        try {
            if (!terminal.isCardPresent()) {
                throw CardOperationException.state(
                        "Reader đã chọn không có thẻ hoặc simulator chưa sẵn sàng.");
            }

            candidate = terminal.connect("*");
            CardChannel candidateChannel = candidate.getBasicChannel();
            ApduResponse selectResponse = ApduResponse.from(
                    candidateChannel.transmit(ApduCommands.selectApplet(appletAid)));
            if (!selectResponse.isSuccess()) {
                disconnectQuietly(candidate);
                throw CardOperationException.status(
                        "SELECT applet AID " + toHex(appletAid),
                        selectResponse.getStatusWord());
            }

            card = candidate;
            channel = candidateChannel;
            connectedReader = terminal.getName();
            return toHex(candidate.getATR().getBytes());
        } catch (CardException exception) {
            disconnectQuietly(candidate);
            clearConnection();
            throw CardOperationException.transport(
                    "Kết nối PC/SC hoặc SELECT applet thất bại.", exception);
        }
    }

    @Override
    public synchronized ApduResponse transmit(
            String operation,
            CommandAPDU command) throws CardOperationException {
        if (channel == null) {
            throw CardOperationException.state("Chưa kết nối Smart Card.");
        }
        try {
            ResponseAPDU response = channel.transmit(command);
            return ApduResponse.from(response);
        } catch (CardException exception) {
            disconnectQuietly(card);
            clearConnection();
            throw CardOperationException.transport(
                    operation + " thất bại do mất kết nối PC/SC.", exception);
        }
    }

    public synchronized void disconnect() throws CardOperationException {
        if (card == null) {
            clearConnection();
            return;
        }
        Card connectedCard = card;
        clearConnection();
        try {
            connectedCard.disconnect(false);
        } catch (CardException exception) {
            throw CardOperationException.transport(
                    "Không thể ngắt kết nối Smart Card an toàn.", exception);
        }
    }

    public synchronized boolean isConnected() {
        return channel != null;
    }

    public synchronized String getConnectedReader() {
        return connectedReader;
    }

    @Override
    public synchronized void close() {
        disconnectQuietly(card);
        clearConnection();
    }

    public static String toHex(byte[] value) {
        char[] digits = "0123456789ABCDEF".toCharArray();
        char[] result = new char[value.length * 2];
        for (int index = 0; index < value.length; index++) {
            int unsigned = value[index] & 0xFF;
            result[index * 2] = digits[unsigned >>> 4];
            result[index * 2 + 1] = digits[unsigned & 0x0F];
        }
        return new String(result);
    }

    private CardTerminal findTerminal(String readerName) throws CardOperationException {
        try {
            for (CardTerminal terminal : TerminalFactory.getDefault().terminals().list()) {
                if (terminal.getName().equals(readerName)) {
                    return terminal;
                }
            }
            throw CardOperationException.state(
                    "PC/SC reader đã chọn không còn khả dụng.");
        } catch (CardException exception) {
            throw CardOperationException.transport(
                    "Không thể truy cập danh sách PC/SC reader.", exception);
        }
    }

    private void disconnectIfConnected() throws CardOperationException {
        if (card != null) {
            disconnect();
        }
    }

    private static void disconnectQuietly(Card target) {
        if (target == null) {
            return;
        }
        try {
            target.disconnect(false);
        } catch (CardException ignored) {
            // Best effort after another transport failure.
        }
    }

    private void clearConnection() {
        card = null;
        channel = null;
        connectedReader = null;
    }
}
