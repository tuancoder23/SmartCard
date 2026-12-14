package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.model.UserCredential;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** CRUD repository for application users; password hashes are write-only projections. */
public final class UserRepository {

    private final ConnectionFactory connections;

    public UserRepository() {
        this(ConnectionFactory.runtime());
    }

    public UserRepository(ConnectionFactory connections) {
        this.connections = connections;
    }

    public List<UserAccount> findAll() throws DatabaseAccessException {
        String sql = "SELECT u.id, u.student_id, u.username, u.display_name, u.role, "
                + "u.status, s.student_code FROM users u LEFT JOIN students s "
                + "ON s.id = u.student_id ORDER BY u.username";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            List<UserAccount> users = new ArrayList<>();
            while (result.next()) {
                users.add(read(result));
            }
            return users;
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc danh sách người dùng.", exception);
        }
    }

    public UserAccount create(UserAccount user, String passwordHash)
            throws DatabaseAccessException {
        String sql = "INSERT INTO users "
                + "(student_id, username, password_hash, display_name, role, status) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {
            if (user.studentId() == null) statement.setNull(1, java.sql.Types.BIGINT);
            else statement.setLong(1, user.studentId());
            statement.setString(2, user.username());
            statement.setString(3, passwordHash);
            statement.setString(4, user.displayName());
            statement.setString(5, user.role());
            statement.setString(6, user.status());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa người dùng.");
                }
                return new UserAccount(keys.getLong(1), user.studentId(), user.username(),
                        user.displayName(), user.role(), user.status(), user.studentCode());
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Không thể thêm người dùng; hãy kiểm tra username không bị trùng.",
                    exception);
        }
    }

    public void update(UserAccount user, String newPasswordHash)
            throws DatabaseAccessException {
        if (user.id() == null) {
            throw new DatabaseAccessException("Thiếu ID người dùng để cập nhật.");
        }
        String sql = newPasswordHash == null
                ? "UPDATE users SET username = ?, display_name = ?, role = ?, status = ? "
                        + "WHERE id = ?"
                : "UPDATE users SET username = ?, display_name = ?, role = ?, status = ?, "
                        + "password_hash = ? WHERE id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, user.username());
            statement.setString(2, user.displayName());
            statement.setString(3, user.role());
            statement.setString(4, user.status());
            int idIndex = 5;
            if (newPasswordHash != null) {
                statement.setString(5, newPasswordHash);
                idIndex = 6;
            }
            statement.setLong(idIndex, user.id());
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Người dùng không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể cập nhật người dùng.", exception);
        }
    }

    public void delete(long id) throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM users WHERE id = ?")) {
            statement.setLong(1, id);
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Người dùng không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Không thể xóa người dùng có lịch sử nghiệp vụ/audit; hãy chuyển sang DISABLED.",
                    exception);
        }
    }

    public Optional<UserCredential> findCredential(String username)
            throws DatabaseAccessException {
        String sql = "SELECT u.id, u.student_id, s.student_code, u.username, u.display_name, "
                + "u.role, u.status, u.password_hash FROM users u LEFT JOIN students s "
                + "ON s.id = u.student_id WHERE u.username = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                return Optional.of(readCredential(result));
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc thông tin xác thực.", exception);
        }
    }

    public Optional<UserCredential> findCredentialById(long id)
            throws DatabaseAccessException {
        String sql = "SELECT u.id, u.student_id, s.student_code, u.username, u.display_name, "
                + "u.role, u.status, u.password_hash FROM users u LEFT JOIN students s "
                + "ON s.id = u.student_id WHERE u.id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                return Optional.of(readCredential(result));
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể kiểm tra lại phiên người dùng.", exception);
        }
    }

    public void updatePasswordHash(long id, String expectedHash, String replacementHash)
            throws DatabaseAccessException {
        String sql = "UPDATE users SET password_hash = ? WHERE id = ? AND password_hash = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, replacementHash);
            statement.setLong(2, id);
            statement.setString(3, expectedHash);
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Password đã thay đổi trong phiên khác.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể nâng cấp password hash.", exception);
        }
    }

    public boolean hasAdmin() throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT 1 FROM users WHERE role = 'ADMIN' LIMIT 1");
                ResultSet result = statement.executeQuery()) {
            return result.next();
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể kiểm tra Admin bootstrap.", exception);
        }
    }

    public UserAccount bootstrapAdmin(UserAccount admin, String passwordHash)
            throws DatabaseAccessException {
        Connection connection = null;
        try {
            connection = connections.open();
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);
            try (PreparedStatement lock = connection.prepareStatement(
                    "SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1 FOR UPDATE");
                    ResultSet result = lock.executeQuery()) {
                if (result.next()) throw new DatabaseAccessException(
                        "Database đã có ADMIN; bootstrap bị từ chối.");
            }
            long id;
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO users (username, password_hash, display_name, role, status) "
                            + "VALUES (?, ?, ?, 'ADMIN', 'ACTIVE')",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, admin.username()); statement.setString(2, passwordHash);
                statement.setString(3, admin.displayName()); statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("MySQL không trả khóa ADMIN.");
                    id = keys.getLong(1);
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO security_audit (actor_user_id, attempted_username, event_type, "
                            + "outcome, target_type, target_id, details, correlation_id) "
                            + "VALUES (?, ?, 'ACCOUNT_CREATED', 'SUCCESS', 'USER', ?, "
                            + "'Initial ADMIN bootstrap', ?)") ) {
                statement.setLong(1, id); statement.setString(2, admin.username());
                statement.setString(3, Long.toString(id));
                statement.setString(4, java.util.UUID.randomUUID().toString());
                statement.executeUpdate();
            }
            connection.commit();
            return new UserAccount(id, admin.username(), admin.displayName(), "ADMIN", "ACTIVE");
        } catch (DatabaseAccessException exception) {
            rollback(connection); throw exception;
        } catch (SQLException exception) {
            rollback(connection);
            throw new DatabaseAccessException("Không thể bootstrap ADMIN.", exception);
        } finally { close(connection); }
    }

    public long findStudentIdByCode(String studentCode) throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT id FROM students WHERE student_code = ?")) {
            statement.setString(1, studentCode);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException("Không tìm thấy sinh viên để liên kết.");
                return result.getLong(1);
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể tìm sinh viên để liên kết.", exception);
        }
    }

    public void linkStudent(long userId, long studentId) throws DatabaseAccessException {
        String sql = "UPDATE users SET student_id = ? WHERE id = ? AND role = 'STUDENT' "
                + "AND student_id IS NULL";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, studentId);
            statement.setLong(2, userId);
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException(
                        "Chỉ liên kết được STUDENT chưa có liên kết; không cho phép tự ý thay đổi.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Không thể liên kết; sinh viên có thể đã thuộc tài khoản khác.", exception);
        }
    }

    private static UserAccount read(ResultSet result) throws SQLException {
        return new UserAccount(
                result.getLong("id"), nullableLong(result, "student_id"), result.getString("username"),
                result.getString("display_name"), result.getString("role"),
                result.getString("status"), result.getString("student_code"));
    }

    private static UserCredential readCredential(ResultSet result) throws SQLException {
        return new UserCredential(result.getLong("id"), nullableLong(result, "student_id"),
                result.getString("student_code"), result.getString("username"),
                result.getString("display_name"), result.getString("role"),
                result.getString("status"), result.getString("password_hash"));
    }

    private static Long nullableLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    private static void rollback(Connection connection) {
        if (connection != null) try { connection.rollback(); } catch (SQLException ignored) { }
    }

    private static void close(Connection connection) {
        if (connection != null) try { connection.close(); } catch (SQLException ignored) { }
    }
}
