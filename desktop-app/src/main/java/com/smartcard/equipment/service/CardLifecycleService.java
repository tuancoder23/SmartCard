package com.smartcard.equipment.service;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.CardTransport;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.SmartCardRecord;
import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.model.StudentProfile;
import com.smartcard.equipment.repository.CardLifecycleRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import com.smartcard.equipment.security.Role;
import com.smartcard.equipment.security.RsaCardAuthenticationService;
import com.smartcard.equipment.security.RsaCardIdentity;
import java.util.Arrays;
import java.util.List;

/** Demo/JAVACOS issuance workflow. A key stays untrusted until all card writes succeed. */
public final class CardLifecycleService {
    private static final char[] DEMO_INITIAL_PIN = "123456".toCharArray();
    private final CardLifecycleRepository cards;
    private final SecurityAuditRepository audit;
    private final AuthorizationService authorization;
    private final RsaCardAuthenticationService rsa;
    private final StudentProfileService profiles = new StudentProfileService();

    public CardLifecycleService(CardLifecycleRepository cards,
            SecurityAuditRepository audit, AuthorizationService authorization,
            RsaCardAuthenticationService rsa) {
        this.cards = cards; this.audit = audit; this.authorization = authorization; this.rsa = rsa;
    }

    public List<SmartCardRecord> findVisible() throws DatabaseAccessException {
        AuthenticatedUser actor = authorization.require(authorization.has(Permission.MANAGE_CARDS)
                ? Permission.MANAGE_CARDS : Permission.VIEW_OWN_PROFILE);
        return actor.role() == Role.STUDENT
                ? cards.findByStudentId(actor.studentId()) : cards.findAll();
    }

    public void issue(Student student, Long replacedCardId,
            CardTransport transport, String readerName) throws Exception {
        AuthenticatedUser actor = authorization.require(Permission.MANAGE_CARDS);
        if (student == null || student.id() == null) throw new DatabaseAccessException(
                "Hãy chọn sinh viên cần phát hành thẻ.");
        StudentProfile profile = new StudentProfile(student.studentCode(), student.fullName(),
                student.birthDate(), student.className());
        byte[] payload = profiles.encode(profile);
        RsaCardIdentity identity = null;
        boolean pending = false;
        boolean cardWritten = false;
        try {
            identity = rsa.readIdentity(transport);
            rsa.verifyPossession(transport, identity);
            verifyInitialPin(transport);
            cards.beginIssuance(student.id(), identity, actor.id(), replacedCardId);
            pending = true;
            transport.transmit("WRITE_PROFILE", ApduCommands.writeProfile(payload))
                    .requireSuccess("Ghi hồ sơ phát hành");
            cardWritten = true;
            byte[] status = transport.transmit("GET_PROFILE_STATUS", ApduCommands.getProfileStatus())
                    .requireSuccess("Xác nhận hồ sơ phát hành").getData();
            if (status.length != 1 || status[0] != 1) throw new DatabaseAccessException(
                    "Applet chưa xác nhận hồ sơ hợp lệ.");
            cards.activate(identity.getCardId());
            record(actor, "CARD_ISSUED", "SUCCESS", student.studentCode(),
                    identity.getFingerprintHex());
        } catch (Exception exception) {
            if (pending && !cardWritten && identity != null) {
                try { cards.markFailed(identity.getCardId(), "CARD_WRITE_FAILED"); }
                catch (Exception ignored) { }
            }
            try { record(actor, "CARD_ISSUED", cardWritten ? "FAILURE" : "REJECTED",
                    student.studentCode(), safe(exception)); } catch (Exception ignored) { }
            throw exception;
        } finally {
            Arrays.fill(payload, (byte) 0);
        }
    }

    /** Completes a PENDING record after a post-write MySQL failure; never resets PIN. */
    public void reconcilePending(Student student, CardTransport transport) throws Exception {
        AuthenticatedUser actor = authorization.require(Permission.MANAGE_CARDS);
        RsaCardIdentity identity = rsa.readIdentity(transport);
        rsa.verifyPossession(transport, identity);
        verifyInitialPin(transport);
        StudentProfile actual = profiles.decode(transport.transmit(
                "READ_PROFILE", ApduCommands.readProfile())
                .requireSuccess("Đọc hồ sơ để đối soát").getData());
        if (!actual.getStudentId().equals(student.studentCode())) throw new DatabaseAccessException(
                "Hồ sơ trên thẻ không khớp sinh viên đã chọn.");
        cards.activate(identity.getCardId());
        record(actor, "CARD_ISSUANCE_RECONCILED", "SUCCESS", student.studentCode(), null);
    }

    public void block(SmartCardRecord card) throws DatabaseAccessException {
        AuthenticatedUser actor = authorization.require(Permission.MANAGE_CARDS);
        cards.block(card.id()); record(actor, "CARD_BLOCKED", "SUCCESS", card.cardIdHex(), null);
    }

    public void revoke(SmartCardRecord card) throws DatabaseAccessException {
        AuthenticatedUser actor = authorization.require(Permission.MANAGE_CARDS);
        cards.revoke(card.id()); record(actor, "CARD_REVOKED", "SUCCESS", card.cardIdHex(), null);
    }

    private static void verifyInitialPin(CardTransport transport) throws Exception {
        char[] initial = Arrays.copyOf(DEMO_INITIAL_PIN, DEMO_INITIAL_PIN.length);
        try {
            transport.transmit("VERIFY_INITIAL_PIN", ApduCommands.verifyPin(initial))
                    .requireSuccess("Xác nhận thẻ còn PIN khởi tạo demo");
        } finally { Arrays.fill(initial, '\0'); }
    }

    private void record(AuthenticatedUser actor, String event, String outcome,
            String target, String details) throws DatabaseAccessException {
        audit.record(actor.id(), actor.username(), event, outcome, null,
                "CARD", target, details);
    }

    private static String safe(Exception exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}
