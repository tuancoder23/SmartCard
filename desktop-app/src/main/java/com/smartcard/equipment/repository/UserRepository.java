package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserAccount;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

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
        String sql = "SELECT id, username, display_name, role, status "
                + "FROM users ORDER BY username";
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
                + "(username, password_hash, display_name, role, status) VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, user.username());
            statement.setString(2, passwordHash);
            statement.setString(3, user.displayName());
            statement.setString(4, user.role());
            statement.setString(5, user.status());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa người dùng.");
                }
                return new UserAccount(keys.getLong(1), user.username(),
                        user.displayName(), user.role(), user.status());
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
                    "Không thể xóa người dùng đã xử lý phiếu; hãy chuyển sang DISABLED.",
                    exception);
        }
    }

    private static UserAccount read(ResultSet result) throws SQLException {
        return new UserAccount(
                result.getLong("id"), result.getString("username"),
                result.getString("display_name"), result.getString("role"),
                result.getString("status"));
    }
}
