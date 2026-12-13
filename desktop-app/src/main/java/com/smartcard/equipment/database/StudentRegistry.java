package com.smartcard.equipment.database;

import com.smartcard.equipment.model.StudentProfile;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;

/** Transactional student/card reservation committed after a successful card write. */
public final class StudentRegistry {

    public Registration reserve(StudentProfile profile, byte[] cardId)
            throws StudentRegistryException {
        if (profile == null) {
            throw new StudentRegistryException("Thiếu hồ sơ sinh viên để đăng ký.");
        }
        if (cardId == null || cardId.length != 8) {
            throw new StudentRegistryException("Card ID phải có đúng 8 byte.");
        }
        DatabaseConfig config = DatabaseConfig.fromEnvironment();
        Connection connection = null;
        byte[] cardIdCopy = Arrays.copyOf(cardId, cardId.length);
        try {
            connection = java.sql.DriverManager.getConnection(
                    config.getUrl(), config.getUser(), config.getPassword());
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);

            Long studentId = lockStudent(connection, profile.getStudentId());
            CardMapping card = lockCard(connection, cardIdCopy);
            if (studentId != null) {
                Long mappedCardId = findStudentCard(connection, studentId);
                if (mappedCardId != null && (card == null || !mappedCardId.equals(card.id()))) {
                    throw new StudentRegistryException("Mã sinh viên đã được gán cho thẻ khác.");
                }
            }
            if (card != null && card.studentId() != null
                    && (studentId == null || !card.studentId().equals(studentId))) {
                throw new StudentRegistryException(
                        "Thẻ hiện tại đã được gán cho mã sinh viên khác.");
            }

            if (studentId == null) {
                studentId = insertStudent(connection, profile);
            } else {
                updateStudent(connection, studentId, profile);
            }
            if (card == null) {
                insertCard(connection, studentId, cardIdCopy);
            } else if (card.studentId() == null) {
                assignCard(connection, card.id(), studentId);
            }
            return new Registration(connection, cardIdCopy);
        } catch (StudentRegistryException exception) {
            rollbackAndClose(connection);
            Arrays.fill(cardIdCopy, (byte) 0x00);
            throw exception;
        } catch (SQLException exception) {
            rollbackAndClose(connection);
            Arrays.fill(cardIdCopy, (byte) 0x00);
            if ("23000".equals(exception.getSQLState())) {
                throw new StudentRegistryException(
                        "Mã sinh viên hoặc thẻ đã được đăng ký ở phiên khác.", exception);
            }
            throw new StudentRegistryException(
                    "Không thể đồng bộ hồ sơ sinh viên với MySQL.", exception);
        }
    }

    private static Long lockStudent(Connection connection, String code) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM students WHERE student_code = ? FOR UPDATE")) {
            statement.setString(1, code);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : null;
            }
        }
    }

    private static CardMapping lockCard(Connection connection, byte[] cardId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, student_id FROM cards WHERE card_uid = ? FOR UPDATE")) {
            statement.setBytes(1, cardId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                long studentId = result.getLong("student_id");
                return new CardMapping(
                        result.getLong("id"), result.wasNull() ? null : studentId);
            }
        }
    }

    private static Long findStudentCard(Connection connection, long studentId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM cards WHERE student_id = ? FOR UPDATE")) {
            statement.setLong(1, studentId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getLong(1) : null;
            }
        }
    }

    private static long insertStudent(Connection connection, StudentProfile profile)
            throws SQLException {
        String sql = "INSERT INTO students "
                + "(student_code, full_name, birth_date, class_name, status) "
                + "VALUES (?, ?, ?, ?, 'ACTIVE')";
        try (PreparedStatement statement = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            bindProfile(statement, profile);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa sinh viên.");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void updateStudent(
            Connection connection, long studentId, StudentProfile profile) throws SQLException {
        String sql = "UPDATE students SET full_name = ?, birth_date = ?, class_name = ?, "
                + "status = 'ACTIVE' WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, profile.getFullName());
            statement.setObject(2, profile.getBirthDate());
            statement.setString(3, profile.getClassName());
            statement.setLong(4, studentId);
            statement.executeUpdate();
        }
    }

    private static void insertCard(Connection connection, long studentId, byte[] cardId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO cards (card_uid, student_id, status) VALUES (?, ?, 'ACTIVE')")) {
            statement.setBytes(1, cardId);
            statement.setLong(2, studentId);
            statement.executeUpdate();
        }
    }

    private static void assignCard(Connection connection, long cardRowId, long studentId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE cards SET student_id = ?, status = 'ACTIVE', revoked_at = NULL "
                        + "WHERE id = ?")) {
            statement.setLong(1, studentId);
            statement.setLong(2, cardRowId);
            statement.executeUpdate();
        }
    }

    private static void bindProfile(PreparedStatement statement, StudentProfile profile)
            throws SQLException {
        statement.setString(1, profile.getStudentId());
        statement.setString(2, profile.getFullName());
        statement.setObject(3, profile.getBirthDate());
        statement.setString(4, profile.getClassName());
    }

    private static void rollbackAndClose(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Preserve the original failure.
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Preserve the original failure.
        }
    }

    private record CardMapping(long id, Long studentId) {
    }

    /** Open reservation committed only after the matching card write succeeds. */
    public static final class Registration implements AutoCloseable {

        private Connection connection;
        private final byte[] cardId;
        private boolean committed;

        private Registration(Connection connection, byte[] cardId) {
            this.connection = connection;
            this.cardId = cardId;
        }

        public void commit() throws StudentRegistryException {
            if (connection == null) {
                throw new StudentRegistryException("Đăng ký sinh viên đã đóng.");
            }
            try {
                connection.commit();
                committed = true;
            } catch (SQLException exception) {
                throw new StudentRegistryException(
                        "Ghi thẻ thành công nhưng không thể hoàn tất đăng ký MySQL; "
                                + "cần đối soát lại.", exception);
            }
        }

        @Override
        public void close() {
            Connection current = connection;
            connection = null;
            try {
                if (current != null && !committed) {
                    current.rollback();
                }
            } catch (SQLException ignored) {
                // Best effort rollback on card/database failure.
            } finally {
                if (current != null) {
                    try {
                        current.close();
                    } catch (SQLException ignored) {
                        // Best effort close.
                    }
                }
                Arrays.fill(cardId, (byte) 0x00);
            }
        }
    }
}
