package com.smartcard.equipment.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;

/** MySQL-backed uniqueness reservation for student IDs and card IDs. */
public final class StudentRegistry {

    private static final String LOCK_SQL =
            "SELECT student_id, card_id FROM student_card_registry "
                    + "WHERE student_id = ? OR card_id = ? FOR UPDATE";
    private static final String INSERT_SQL =
            "INSERT INTO student_card_registry (student_id, card_id) VALUES (?, ?)";
    private static final String TOUCH_SQL =
            "UPDATE student_card_registry SET updated_at = CURRENT_TIMESTAMP(6) "
                    + "WHERE student_id = ? AND card_id = ?";

    public Registration reserve(String studentId, byte[] cardId)
            throws StudentRegistryException {
        if (studentId == null || !studentId.matches("SV[0-9]{5,12}")) {
            throw new StudentRegistryException("Mã sinh viên không hợp lệ để đăng ký.");
        }
        if (cardId == null || cardId.length != 8) {
            throw new StudentRegistryException("Card ID phải có đúng 8 byte.");
        }

        DatabaseConfig config = DatabaseConfig.fromEnvironment();
        Connection connection = null;
        byte[] cardIdCopy = Arrays.copyOf(cardId, cardId.length);
        try {
            connection = DriverManager.getConnection(
                    config.getUrl(), config.getUser(), config.getPassword());
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);

            boolean exactMappingFound = false;
            try (PreparedStatement statement = connection.prepareStatement(LOCK_SQL)) {
                statement.setString(1, studentId);
                statement.setBytes(2, cardIdCopy);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        String existingStudentId = result.getString(1);
                        byte[] existingCardId = result.getBytes(2);
                        try {
                            boolean sameStudent = studentId.equals(existingStudentId);
                            boolean sameCard = Arrays.equals(cardIdCopy, existingCardId);
                            if (sameStudent && sameCard) {
                                exactMappingFound = true;
                            } else if (sameStudent) {
                                throw new StudentRegistryException(
                                        "Mã sinh viên đã được gán cho thẻ khác.");
                            } else if (sameCard) {
                                throw new StudentRegistryException(
                                        "Thẻ hiện tại đã được gán cho mã sinh viên khác.");
                            }
                        } finally {
                            if (existingCardId != null) {
                                Arrays.fill(existingCardId, (byte) 0x00);
                            }
                        }
                    }
                }
            }

            if (exactMappingFound) {
                try (PreparedStatement statement = connection.prepareStatement(TOUCH_SQL)) {
                    statement.setString(1, studentId);
                    statement.setBytes(2, cardIdCopy);
                    statement.executeUpdate();
                }
            } else {
                try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
                    statement.setString(1, studentId);
                    statement.setBytes(2, cardIdCopy);
                    statement.executeUpdate();
                }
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
                    "Không thể kiểm tra tính duy nhất của mã sinh viên trong MySQL.",
                    exception);
        }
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
                                + "cần đối soát lại.",
                        exception);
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
