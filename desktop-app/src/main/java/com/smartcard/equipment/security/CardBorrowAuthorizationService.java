package com.smartcard.equipment.security;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.CardTransport;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.CardStudentLink;
import com.smartcard.equipment.repository.CardStudentRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import java.time.Clock;
import java.util.Arrays;

/** Creates non-forgeable, short-lived borrow evidence after RSA, PIN and ownership checks. */
public final class CardBorrowAuthorizationService {
    private final AuthorizationService authorization;
    private final SessionManager sessions;
    private final RsaCardAuthenticationService rsa;
    private final CardStudentRepository cards;
    private final SecurityAuditRepository audit;
    private final Clock clock;

    public CardBorrowAuthorizationService(AuthorizationService authorization,
            SessionManager sessions, RsaCardAuthenticationService rsa) {
        this(authorization, sessions, rsa, new CardStudentRepository(),
                new SecurityAuditRepository(), Clock.systemUTC());
    }

    public CardBorrowAuthorizationService(AuthorizationService authorization,
            SessionManager sessions, RsaCardAuthenticationService rsa,
            CardStudentRepository cards, SecurityAuditRepository audit, Clock clock) {
        this.authorization = authorization; this.sessions = sessions; this.rsa = rsa;
        this.cards = cards; this.audit = audit; this.clock = clock;
    }

    public BorrowAuthorizationContext authorize(CardTransport transport, String readerName,
            String requestedStudentCode, char[] pin) throws Exception {
        AuthenticatedUser actor = sessions.requireUser();
        if (actor.role() == Role.STUDENT) authorization.require(Permission.BORROW_FOR_SELF);
        else authorization.require(Permission.BORROW_FOR_STUDENT);
        byte[] cardId = null;
        try {
            CardAuthenticationResult rsaResult = rsa.authenticate(transport, readerName);
            cardId = rsaResult.getCardId();
            cards.requirePinReady(cardId);
            transport.transmit("VERIFY_PIN", ApduCommands.verifyPin(pin))
                    .requireSuccess("Xác thực PIN để mượn thiết bị");
            Long requiredStudent = actor.role() == Role.STUDENT ? actor.studentId() : null;
            String requested = actor.role() == Role.STUDENT ? null : normalizeStudentCode(requestedStudentCode);
            CardStudentLink link = cards.requireActiveLink(cardId, requiredStudent, requested);
            BorrowAuthorization evidence = new BorrowAuthorization(sessions.requireSessionId(),
                    actor.id(), link.studentId(), cardId, clock);
            return new BorrowAuthorizationContext(link.studentId(), link.studentCode(), cardId, evidence);
        } catch (Exception exception) {
            audit.record(actor.id(), actor.username(), "CARD_BORROW_AUTH", "REJECTED",
                    "SMART_CARD_AUTH_FAILED", "STUDENT", requestedStudentCode, safeMessage(exception));
            throw exception;
        } finally {
            if (pin != null) Arrays.fill(pin, '\0');
            if (cardId != null) Arrays.fill(cardId, (byte) 0);
        }
    }

    private static String normalizeStudentCode(String value) throws DatabaseAccessException {
        if (value == null || !value.trim().matches("SV[0-9]{5,12}")) {
            throw new DatabaseAccessException("Cần nhập mã sinh viên hợp lệ trước khi xác thực thẻ.");
        }
        return value.trim();
    }

    private static String safeMessage(Exception exception) {
        String value = exception.getMessage();
        return value == null ? exception.getClass().getSimpleName() : value;
    }
}
