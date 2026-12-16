package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.CardStudentLink;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class CardStudentRepository {
    private final ConnectionFactory connections;
    public CardStudentRepository() { this(ConnectionFactory.runtime()); }
    public CardStudentRepository(ConnectionFactory connections) { this.connections = connections; }

    public CardStudentLink requireActiveLink(byte[] cardId, Long requiredStudentId,
            String requestedStudentCode) throws DatabaseAccessException {
        String sql = "SELECT s.id, s.student_code FROM cards c JOIN students s "
                + "ON s.id = c.student_id WHERE c.card_uid = ? AND c.status = 'ACTIVE' "
                + "AND c.must_change_pin = FALSE "
                + "AND s.status = 'ACTIVE' AND (? IS NULL OR s.id = ?) "
                + "AND (? IS NULL OR s.student_code = ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, cardId);
            if (requiredStudentId == null) { statement.setNull(2, java.sql.Types.BIGINT); statement.setNull(3, java.sql.Types.BIGINT); }
            else { statement.setLong(2, requiredStudentId); statement.setLong(3, requiredStudentId); }
            if (requestedStudentCode == null) { statement.setNull(4, java.sql.Types.VARCHAR); statement.setNull(5, java.sql.Types.VARCHAR); }
            else { statement.setString(4, requestedStudentCode); statement.setString(5, requestedStudentCode); }
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException(
                        "Smart Card không ACTIVE hoặc không thuộc đúng sinh viên.");
                return new CardStudentLink(result.getLong(1), result.getString(2), cardId);
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể kiểm tra liên kết Smart Card.", exception);
        }
    }

    public void requirePinReady(byte[] cardId) throws DatabaseAccessException {
        String sql = "SELECT must_change_pin FROM cards WHERE card_uid = ? AND status = 'ACTIVE'";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, cardId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException("Smart Card không ACTIVE.");
                if (result.getBoolean(1)) throw new DatabaseAccessException(
                        "Smart Card bắt buộc đổi PIN lần đầu trước khi mượn thiết bị.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể kiểm tra chính sách PIN của thẻ.", exception);
        }
    }
}

