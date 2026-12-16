package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Loan;
import com.smartcard.equipment.model.LoanItem;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Transactional repository for multi-equipment borrowing and per-item returns. */
public final class LoanRepository {

    private final ConnectionFactory connections;

    public LoanRepository() {
        this(ConnectionFactory.runtime());
    }

    public LoanRepository(ConnectionFactory connections) {
        this.connections = connections;
    }

    public String createLoan(
            String studentCode,
            String handlerUsername,
            LocalDateTime dueAt,
            List<String> requestedCodes,
            String note) throws DatabaseAccessException {
        List<String> equipmentCodes = normalizedCodes(requestedCodes);
        Connection connection = null;
        try {
            connection = connections.open();
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);

            StudentCard studentCard = lockStudentCard(connection, studentCode);
            long handlerId = lockHandler(connection, handlerUsername);
            List<Long> equipmentIds = new ArrayList<>();
            for (String code : equipmentCodes) {
                equipmentIds.add(lockAvailableEquipment(connection, code));
            }

            String loanCode = UUID.randomUUID().toString();
            long loanId = insertLoan(
                    connection, loanCode, studentCard, handlerId, dueAt, note);
            for (int index = 0; index < equipmentIds.size(); index++) {
                insertLoanItem(connection, loanId, equipmentIds.get(index));
                markBorrowed(connection, equipmentIds.get(index), equipmentCodes.get(index));
            }
            connection.commit();
            return loanCode;
        } catch (DatabaseAccessException exception) {
            rollback(connection);
            throw exception;
        } catch (SQLException exception) {
            rollback(connection);
            throw new DatabaseAccessException(
                    "Không thể tạo phiếu mượn; toàn bộ thay đổi đã được rollback.", exception);
        } finally {
            close(connection);
        }
    }

    /** Secured Task 08 path: identities come from the validated session/evidence. */
    public String createAuthorizedLoan(long studentId, long handlerId, byte[] cardUid,
            LocalDateTime dueAt, List<String> requestedCodes, String note)
            throws DatabaseAccessException {
        List<String> equipmentCodes = normalizedCodes(requestedCodes);
        Connection connection = null;
        try {
            connection = connections.open();
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);
            StudentCard studentCard = lockStudentCard(connection, studentId, cardUid);
            lockHandler(connection, handlerId);
            List<Long> equipmentIds = new ArrayList<>();
            for (String code : equipmentCodes) equipmentIds.add(lockAvailableEquipment(connection, code));
            String loanCode = UUID.randomUUID().toString();
            long loanId = insertLoan(connection, loanCode, studentCard, handlerId, dueAt, note);
            for (int index = 0; index < equipmentIds.size(); index++) {
                insertLoanItem(connection, loanId, equipmentIds.get(index));
                markBorrowed(connection, equipmentIds.get(index), equipmentCodes.get(index));
            }
            connection.commit();
            return loanCode;
        } catch (DatabaseAccessException exception) {
            rollback(connection); throw exception;
        } catch (SQLException exception) {
            rollback(connection);
            throw new DatabaseAccessException(
                    "Không thể tạo phiếu mượn; toàn bộ thay đổi đã được rollback.", exception);
        } finally { close(connection); }
    }

    public void returnItem(long loanId, long loanItemId, String returnNote)
            throws DatabaseAccessException {
        Connection connection = null;
        try {
            connection = connections.open();
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);

            long equipmentId = lockBorrowedItem(connection, loanId, loanItemId);
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE loan_items SET status = 'RETURNED', "
                            + "returned_at = CURRENT_TIMESTAMP(6), return_note = ? "
                            + "WHERE id = ? AND status = 'BORROWED'")) {
                statement.setString(1, blankToNull(returnNote));
                statement.setLong(2, loanItemId);
                requireOne(statement.executeUpdate(), "Thiết bị trong phiếu đã được trả.");
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE equipment SET status = 'AVAILABLE' "
                            + "WHERE id = ? AND status = 'BORROWED'")) {
                statement.setLong(1, equipmentId);
                requireOne(statement.executeUpdate(), "Trạng thái thiết bị không còn là BORROWED.");
            }

            int remaining = countOutstanding(connection, loanId);
            try (PreparedStatement statement = connection.prepareStatement(
                    remaining == 0
                            ? "UPDATE loans SET status = 'RETURNED', "
                                    + "returned_at = CURRENT_TIMESTAMP(6) WHERE id = ?"
                            : "UPDATE loans SET status = 'PARTIALLY_RETURNED' WHERE id = ?")) {
                statement.setLong(1, loanId);
                requireOne(statement.executeUpdate(), "Phiếu mượn không còn tồn tại.");
            }
            connection.commit();
        } catch (DatabaseAccessException exception) {
            rollback(connection);
            throw exception;
        } catch (SQLException exception) {
            rollback(connection);
            throw new DatabaseAccessException(
                    "Không thể trả thiết bị; toàn bộ thay đổi đã được rollback.", exception);
        } finally {
            close(connection);
        }
    }

    public List<Loan> findAll() throws DatabaseAccessException {
        String sql = "SELECT l.id, l.loan_code, s.student_code, s.full_name, "
                + "u.username, l.borrowed_at, l.due_at, l.returned_at, l.status, "
                + "COUNT(li.id) item_count, "
                + "SUM(CASE WHEN li.status = 'BORROWED' THEN 1 ELSE 0 END) outstanding_count "
                + "FROM loans l JOIN students s ON s.id = l.student_id "
                + "JOIN users u ON u.id = l.handled_by_user_id "
                + "JOIN loan_items li ON li.loan_id = l.id "
                + "GROUP BY l.id, l.loan_code, s.student_code, s.full_name, u.username, "
                + "l.borrowed_at, l.due_at, l.returned_at, l.status "
                + "ORDER BY l.borrowed_at DESC";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            List<Loan> loans = new ArrayList<>();
            while (result.next()) {
                loans.add(new Loan(
                        result.getLong("id"), result.getString("loan_code"),
                        result.getString("student_code"), result.getString("full_name"),
                        result.getString("username"),
                        localDateTime(result, "borrowed_at"),
                        localDateTime(result, "due_at"),
                        localDateTime(result, "returned_at"),
                        result.getString("status"), result.getInt("item_count"),
                        result.getInt("outstanding_count")));
            }
            return loans;
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc danh sách phiếu mượn.", exception);
        }
    }

    public List<Loan> findByStudentId(long studentId) throws DatabaseAccessException {
        String sql = "SELECT l.id, l.loan_code, s.student_code, s.full_name, "
                + "u.username, l.borrowed_at, l.due_at, l.returned_at, l.status, "
                + "COUNT(li.id) item_count, "
                + "SUM(CASE WHEN li.status = 'BORROWED' THEN 1 ELSE 0 END) outstanding_count "
                + "FROM loans l JOIN students s ON s.id = l.student_id "
                + "JOIN users u ON u.id = l.handled_by_user_id "
                + "JOIN loan_items li ON li.loan_id = l.id WHERE l.student_id = ? "
                + "GROUP BY l.id, l.loan_code, s.student_code, s.full_name, u.username, "
                + "l.borrowed_at, l.due_at, l.returned_at, l.status ORDER BY l.borrowed_at DESC";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, studentId);
            try (ResultSet result = statement.executeQuery()) {
                List<Loan> loans = new ArrayList<>();
                while (result.next()) loans.add(readLoan(result));
                return loans;
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc lịch sử mượn của sinh viên.", exception);
        }
    }

    public List<LoanItem> findItems(long loanId) throws DatabaseAccessException {
        String sql = "SELECT li.id, e.id equipment_id, e.equipment_code, "
                + "e.equipment_name, li.status, li.returned_at "
                + "FROM loan_items li JOIN equipment e ON e.id = li.equipment_id "
                + "WHERE li.loan_id = ? ORDER BY e.equipment_code";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, loanId);
            try (ResultSet result = statement.executeQuery()) {
                List<LoanItem> items = new ArrayList<>();
                while (result.next()) {
                    items.add(new LoanItem(
                            result.getLong("id"), result.getLong("equipment_id"),
                            result.getString("equipment_code"),
                            result.getString("equipment_name"), result.getString("status"),
                            localDateTime(result, "returned_at")));
                }
                return items;
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc chi tiết phiếu mượn.", exception);
        }
    }

    public List<LoanItem> findItemsForStudent(long loanId, long studentId)
            throws DatabaseAccessException {
        String sql = "SELECT li.id, e.id equipment_id, e.equipment_code, "
                + "e.equipment_name, li.status, li.returned_at FROM loan_items li "
                + "JOIN loans l ON l.id = li.loan_id JOIN equipment e ON e.id = li.equipment_id "
                + "WHERE li.loan_id = ? AND l.student_id = ? ORDER BY e.equipment_code";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, loanId); statement.setLong(2, studentId);
            try (ResultSet result = statement.executeQuery()) {
                List<LoanItem> items = new ArrayList<>();
                while (result.next()) items.add(new LoanItem(result.getLong("id"),
                        result.getLong("equipment_id"), result.getString("equipment_code"),
                        result.getString("equipment_name"), result.getString("status"),
                        localDateTime(result, "returned_at")));
                return items;
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc chi tiết phiếu của sinh viên.", exception);
        }
    }

    private static StudentCard lockStudentCard(Connection connection, String code)
            throws SQLException, DatabaseAccessException {
        String sql = "SELECT s.id student_id, c.id card_id FROM students s "
                + "JOIN cards c ON c.student_id = s.id "
                + "WHERE s.student_code = ? AND s.status = 'ACTIVE' "
                + "AND c.status = 'ACTIVE' FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, code);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DatabaseAccessException(
                            "Sinh viên chưa ACTIVE hoặc chưa có Smart Card ACTIVE.");
                }
                return new StudentCard(result.getLong("student_id"), result.getLong("card_id"));
            }
        }
    }

    private static StudentCard lockStudentCard(Connection connection, long studentId, byte[] cardUid)
            throws SQLException, DatabaseAccessException {
        String sql = "SELECT s.id student_id, c.id card_id FROM students s JOIN cards c "
                + "ON c.student_id = s.id JOIN trusted_card_keys k ON k.card_id = c.card_uid "
                + "WHERE s.id = ? AND c.card_uid = ? AND s.status = 'ACTIVE' "
                + "AND c.status = 'ACTIVE' AND c.must_change_pin = FALSE "
                + "AND k.key_status = 'ACTIVE' FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, studentId); statement.setBytes(2, cardUid);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException(
                        "Sinh viên, Smart Card hoặc RSA key không còn ACTIVE.");
                return new StudentCard(result.getLong(1), result.getLong(2));
            }
        }
    }

    private static long lockHandler(Connection connection, String username)
            throws SQLException, DatabaseAccessException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM users WHERE username = ? AND status = 'ACTIVE' FOR UPDATE")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DatabaseAccessException("Người xử lý không tồn tại hoặc đã bị khóa.");
                }
                return result.getLong(1);
            }
        }
    }

    private static void lockHandler(Connection connection, long userId)
            throws SQLException, DatabaseAccessException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT role FROM users WHERE id = ? AND status = 'ACTIVE' FOR UPDATE")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException(
                        "Tài khoản xử lý không còn ACTIVE.");
            }
        }
    }

    private static Loan readLoan(ResultSet result) throws SQLException {
        return new Loan(result.getLong("id"), result.getString("loan_code"),
                result.getString("student_code"), result.getString("full_name"),
                result.getString("username"), localDateTime(result, "borrowed_at"),
                localDateTime(result, "due_at"), localDateTime(result, "returned_at"),
                result.getString("status"), result.getInt("item_count"),
                result.getInt("outstanding_count"));
    }

    private static long lockAvailableEquipment(Connection connection, String code)
            throws SQLException, DatabaseAccessException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, status FROM equipment WHERE equipment_code = ? FOR UPDATE")) {
            statement.setString(1, code);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DatabaseAccessException("Không tìm thấy thiết bị " + code + ".");
                }
                if (!"AVAILABLE".equals(result.getString("status"))) {
                    throw new DatabaseAccessException("Thiết bị " + code + " không khả dụng.");
                }
                return result.getLong("id");
            }
        }
    }

    private static long insertLoan(
            Connection connection,
            String loanCode,
            StudentCard studentCard,
            long handlerId,
            LocalDateTime dueAt,
            String note) throws SQLException {
        String sql = "INSERT INTO loans "
                + "(loan_code, student_id, card_id, handled_by_user_id, due_at, note) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, loanCode);
            statement.setLong(2, studentCard.studentId);
            statement.setLong(3, studentCard.cardId);
            statement.setLong(4, handlerId);
            statement.setObject(5, dueAt);
            statement.setString(6, blankToNull(note));
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa phiếu mượn.");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void insertLoanItem(Connection connection, long loanId, long equipmentId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO loan_items (loan_id, equipment_id) VALUES (?, ?)")) {
            statement.setLong(1, loanId);
            statement.setLong(2, equipmentId);
            statement.executeUpdate();
        }
    }

    private static void markBorrowed(Connection connection, long equipmentId, String code)
            throws SQLException, DatabaseAccessException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE equipment SET status = 'BORROWED' "
                        + "WHERE id = ? AND status = 'AVAILABLE'")) {
            statement.setLong(1, equipmentId);
            requireOne(statement.executeUpdate(), "Thiết bị " + code + " vừa được mượn ở phiên khác.");
        }
    }

    private static long lockBorrowedItem(Connection connection, long loanId, long itemId)
            throws SQLException, DatabaseAccessException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT equipment_id, status FROM loan_items "
                        + "WHERE id = ? AND loan_id = ? FOR UPDATE")) {
            statement.setLong(1, itemId);
            statement.setLong(2, loanId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new DatabaseAccessException("Thiết bị không thuộc phiếu đã chọn.");
                }
                if (!"BORROWED".equals(result.getString("status"))) {
                    throw new DatabaseAccessException("Thiết bị trong phiếu đã được trả.");
                }
                return result.getLong("equipment_id");
            }
        }
    }

    private static int countOutstanding(Connection connection, long loanId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM loan_items WHERE loan_id = ? AND status = 'BORROWED'")) {
            statement.setLong(1, loanId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private static List<String> normalizedCodes(List<String> requested)
            throws DatabaseAccessException {
        if (requested == null) {
            throw new DatabaseAccessException("Phiếu mượn phải có ít nhất một thiết bị.");
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String value : requested) {
            if (value != null && !value.trim().isEmpty()) {
                unique.add(value.trim().toUpperCase(java.util.Locale.ROOT));
            }
        }
        if (unique.isEmpty()) {
            throw new DatabaseAccessException("Phiếu mượn phải có ít nhất một thiết bị.");
        }
        List<String> result = new ArrayList<>(unique);
        result.sort(String::compareTo);
        return result;
    }

    private static LocalDateTime localDateTime(ResultSet result, String column)
            throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    private static void requireOne(int count, String message) throws DatabaseAccessException {
        if (count != 1) {
            throw new DatabaseAccessException(message);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static void rollback(Connection connection) {
        if (connection != null) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                // Preserve the original failure.
            }
        }
    }

    private static void close(Connection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // Best effort after commit/rollback.
            }
        }
    }

    private record StudentCard(long studentId, long cardId) {
    }
}
