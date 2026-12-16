package com.smartcard.equipment.service;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.CardTransport;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.repository.CardLifecycleRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import java.util.Arrays;

/** Enforces first-use PIN change at the service boundary without persisting PIN values. */
public final class FirstPinChangeService {
    private final CardLifecycleRepository cards;
    private final SecurityAuditRepository audit;
    private final AuthorizationService authorization;

    public FirstPinChangeService(CardLifecycleRepository cards,
            SecurityAuditRepository audit, AuthorizationService authorization) {
        this.cards = cards; this.audit = audit; this.authorization = authorization;
    }

    public boolean isRequired(CardTransport transport) throws Exception {
        AuthenticatedUser actor = authorization.require(Permission.VIEW_OWN_PROFILE);
        byte[] id = readId(transport);
        try { return cards.mustChangePin(id, actor.studentId()); }
        finally { Arrays.fill(id, (byte) 0); }
    }

    public void requireReady(CardTransport transport) throws Exception {
        if (isRequired(transport)) throw new DatabaseAccessException(
                "Bạn phải đổi PIN lần đầu trước khi sử dụng chức năng yêu cầu PIN.");
    }

    public void change(CardTransport transport, char[] oldPin, char[] newPin,
            char[] confirmation) throws Exception {
        byte[] id = null;
        try {
            AuthenticatedUser actor = authorization.require(Permission.VIEW_OWN_PROFILE);
            validate(newPin, confirmation);
            id = readId(transport);
            if (!cards.mustChangePin(id, actor.studentId())) throw new DatabaseAccessException(
                    "Thẻ này không ở trạng thái bắt buộc đổi PIN.");
            try {
                byte[] cardId = id;
                changeOnCard(transport, oldPin, newPin, confirmation,
                        () -> cards.markPinChanged(cardId, actor.studentId()));
            } catch (DatabaseAccessException exception) {
                try { record(actor, "FIRST_PIN_CHANGE_RECONCILE_REQUIRED", "FAILURE",
                        exception.getMessage()); } catch (Exception ignored) { }
                throw exception;
            }
            try { record(actor, "FIRST_PIN_CHANGED", "SUCCESS", null); }
            catch (DatabaseAccessException ignored) { }
        } finally {
            wipe(oldPin, newPin, confirmation);
            if (id != null) Arrays.fill(id, (byte) 0);
        }
    }

    public void reconcile(CardTransport transport, char[] currentPin) throws Exception {
        AuthenticatedUser actor = authorization.require(Permission.VIEW_OWN_PROFILE);
        byte[] id = readId(transport);
        try {
            if (!cards.mustChangePin(id, actor.studentId())) throw new DatabaseAccessException(
                    "Không có trạng thái PIN cần đối soát.");
            transport.transmit("VERIFY_PIN", ApduCommands.verifyPin(currentPin))
                    .requireSuccess("Xác minh PIN hiện tại để đối soát");
            cards.markPinChanged(id, actor.studentId());
            record(actor, "FIRST_PIN_RECONCILED", "SUCCESS", null);
        } finally {
            if (currentPin != null) Arrays.fill(currentPin, '\0');
            Arrays.fill(id, (byte) 0);
        }
    }

    private static byte[] readId(CardTransport transport) throws Exception {
        byte[] id = transport.transmit("GET_CARD_ID", ApduCommands.getCardId())
                .requireSuccess("Đọc Card ID").getData();
        if (id.length != 8) throw new DatabaseAccessException("Card ID không hợp lệ.");
        return id;
    }

    private static void validate(char[] pin, char[] confirmation)
            throws DatabaseAccessException {
        if (pin == null || pin.length != 6) throw new DatabaseAccessException(
                "PIN mới phải có đúng 6 chữ số.");
        for (char value : pin) if (value < '0' || value > '9')
            throw new DatabaseAccessException("PIN mới phải có đúng 6 chữ số.");
        if (!Arrays.equals(pin, confirmation)) throw new DatabaseAccessException(
                "Xác nhận PIN mới không khớp.");
    }

    static void changeOnCard(CardTransport transport, char[] oldPin, char[] newPin,
            char[] confirmation, CheckedAction afterApplet) throws Exception {
        validate(newPin, confirmation);
        transport.transmit("CHANGE_PIN", ApduCommands.changePin(oldPin, newPin))
                .requireSuccess("Đổi PIN lần đầu");
        afterApplet.run();
    }

    private void record(AuthenticatedUser actor, String event, String outcome, String details)
            throws DatabaseAccessException {
        audit.record(actor.id(), actor.username(), event, outcome, null,
                "CARD_PIN_POLICY", Long.toString(actor.studentId()), details);
    }

    private static void wipe(char[]... values) {
        for (char[] value : values) if (value != null) Arrays.fill(value, '\0');
    }

    @FunctionalInterface interface CheckedAction { void run() throws Exception; }
}
