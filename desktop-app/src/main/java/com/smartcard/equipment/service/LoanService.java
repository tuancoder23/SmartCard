package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Loan;
import com.smartcard.equipment.model.LoanItem;
import com.smartcard.equipment.repository.LoanRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.time.Clock;
import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.BorrowAuthorizationContext;
import com.smartcard.equipment.security.Permission;
import com.smartcard.equipment.security.Role;
import com.smartcard.equipment.security.SessionManager;

/** Application service for atomic multi-equipment loans and partial returns. */
public final class LoanService {

    private final LoanRepository repository;
    private final AuthorizationService authorization;
    private final SessionManager sessions;
    private final Clock clock;

    public LoanService() {
        this(new LoanRepository(), null, null, Clock.systemUTC());
    }

    public LoanService(LoanRepository repository) {
        this(repository, null, null, Clock.systemUTC());
    }

    public LoanService(LoanRepository repository, AuthorizationService authorization,
            SessionManager sessions, Clock clock) {
        this.repository = repository;
        this.authorization = authorization;
        this.sessions = sessions;
        this.clock = clock;
    }

    public String borrow(
            String studentCode,
            String handlerUsername,
            LocalDateTime dueAt,
            List<String> equipmentCodes,
            String note) throws DatabaseAccessException {
        if (studentCode == null || !studentCode.trim().matches("SV[0-9]{5,12}")) {
            throw new DatabaseAccessException("Mã sinh viên không hợp lệ.");
        }
        if (handlerUsername == null || handlerUsername.trim().isEmpty()) {
            throw new DatabaseAccessException("Cần nhập username người xử lý.");
        }
        if (dueAt != null && dueAt.isBefore(LocalDateTime.now())) {
            throw new DatabaseAccessException("Hạn trả phải ở tương lai.");
        }
        return repository.createLoan(
                studentCode.trim(), handlerUsername.trim(), dueAt, equipmentCodes, note);
    }

    public void returnItem(long loanId, long loanItemId, String note)
            throws DatabaseAccessException {
        if (authorization != null) authorization.require(Permission.RETURN_EQUIPMENT);
        repository.returnItem(loanId, loanItemId, note);
    }

    public List<Loan> findAll() throws DatabaseAccessException {
        if (authorization != null) {
            AuthenticatedUser user = sessions.requireUser();
            if (user.role() == Role.STUDENT) {
                authorization.require(Permission.VIEW_OWN_LOANS);
                return repository.findByStudentId(user.studentId());
            }
            authorization.require(Permission.VIEW_ALL_LOANS);
        }
        return repository.findAll();
    }

    public List<LoanItem> findItems(long loanId) throws DatabaseAccessException {
        if (authorization != null) {
            AuthenticatedUser user = sessions.requireUser();
            if (user.role() == Role.STUDENT) {
                authorization.require(Permission.VIEW_OWN_LOANS);
                return repository.findItemsForStudent(loanId, user.studentId());
            }
            authorization.require(Permission.VIEW_ALL_LOANS);
        }
        return repository.findItems(loanId);
    }

    public String borrow(BorrowAuthorizationContext context, LocalDateTime dueAt,
            List<String> equipmentCodes, String note) throws DatabaseAccessException {
        if (authorization == null || sessions == null) {
            throw new DatabaseAccessException("Luồng mượn bảo mật cần session.");
        }
        AuthenticatedUser actor = sessions.requireUser();
        if (actor.role() == Role.STUDENT) {
            authorization.require(Permission.BORROW_FOR_SELF);
            if (!actor.studentId().equals(context.studentId())) {
                throw new DatabaseAccessException("Student chỉ được mượn cho chính mình.");
            }
        } else {
            authorization.require(Permission.BORROW_FOR_STUDENT);
        }
        if (dueAt != null && dueAt.isBefore(LocalDateTime.now(clock))) {
            throw new DatabaseAccessException("Hạn trả phải ở tương lai.");
        }
        byte[] cardId = context.cardId();
        try {
            context.evidence().consume(sessions.requireSessionId(), actor.id(),
                    context.studentId(), cardId, clock);
            return repository.createAuthorizedLoan(context.studentId(), actor.id(), cardId,
                    dueAt, equipmentCodes, note);
        } catch (SecurityException exception) {
            throw new DatabaseAccessException(exception.getMessage(), exception);
        } finally {
            java.util.Arrays.fill(cardId, (byte) 0);
        }
    }
}
