package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import com.smartcard.equipment.model.SecurityAuditEntry;

/** Independent security audit writer so rejected/rolled-back work is still recorded. */
public final class SecurityAuditRepository {
    private final ConnectionFactory connections;

    public SecurityAuditRepository() { this(ConnectionFactory.runtime()); }
    public SecurityAuditRepository(ConnectionFactory connections) { this.connections = connections; }

    public void record(Long actorId, String attemptedUsername, String eventType,
            String outcome, String reasonCode, String targetType, String targetId,
            String details) throws DatabaseAccessException {
        String sql = "INSERT INTO security_audit (actor_user_id, attempted_username, "
                + "event_type, outcome, reason_code, target_type, target_id, details, "
                + "correlation_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            if (actorId == null) statement.setNull(1, Types.BIGINT); else statement.setLong(1, actorId);
            statement.setString(2, limit(attemptedUsername, 64));
            statement.setString(3, eventType);
            statement.setString(4, outcome);
            statement.setString(5, reasonCode);
            statement.setString(6, targetType);
            statement.setString(7, limit(targetId, 64));
            statement.setString(8, limit(details, 500));
            statement.setString(9, UUID.randomUUID().toString());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể ghi security audit.", exception);
        }
    }

    public List<SecurityAuditEntry> findRecent(int limit) throws DatabaseAccessException {
        String sql = "SELECT a.id, u.username actor_username, a.attempted_username, "
                + "a.event_type, a.outcome, a.reason_code, a.target_type, a.target_id, "
                + "a.occurred_at FROM security_audit a LEFT JOIN users u "
                + "ON u.id = a.actor_user_id ORDER BY a.occurred_at DESC LIMIT ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, Math.max(1, Math.min(limit, 1000)));
            try (var result = statement.executeQuery()) {
                List<SecurityAuditEntry> entries = new ArrayList<>();
                while (result.next()) entries.add(new SecurityAuditEntry(
                        result.getLong("id"), result.getString("actor_username"),
                        result.getString("attempted_username"), result.getString("event_type"),
                        result.getString("outcome"), result.getString("reason_code"),
                        result.getString("target_type"), result.getString("target_id"),
                        result.getTimestamp("occurred_at").toLocalDateTime()));
                return entries;
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc security audit.", exception);
        }
    }

    private static String limit(String value, int length) {
        return value == null || value.length() <= length ? value : value.substring(0, length);
    }
}
