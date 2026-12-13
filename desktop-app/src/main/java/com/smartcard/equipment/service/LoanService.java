package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Loan;
import com.smartcard.equipment.model.LoanItem;
import com.smartcard.equipment.repository.LoanRepository;
import java.time.LocalDateTime;
import java.util.List;

/** Application service for atomic multi-equipment loans and partial returns. */
public final class LoanService {

    private final LoanRepository repository;

    public LoanService() {
        this(new LoanRepository());
    }

    public LoanService(LoanRepository repository) {
        this.repository = repository;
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
        repository.returnItem(loanId, loanItemId, note);
    }

    public List<Loan> findAll() throws DatabaseAccessException {
        return repository.findAll();
    }

    public List<LoanItem> findItems(long loanId) throws DatabaseAccessException {
        return repository.findItems(loanId);
    }
}
