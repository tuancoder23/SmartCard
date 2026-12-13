package com.smartcard.equipment.repository;

import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.Equipment;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** CRUD repository for physical equipment units. */
public final class EquipmentRepository {

    private final ConnectionFactory connections;

    public EquipmentRepository() {
        this(ConnectionFactory.runtime());
    }

    public EquipmentRepository(ConnectionFactory connections) {
        this.connections = connections;
    }

    public List<Equipment> findAll() throws DatabaseAccessException {
        String sql = "SELECT id, equipment_code, equipment_name, category, "
                + "description, status FROM equipment ORDER BY equipment_code";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            List<Equipment> equipment = new ArrayList<>();
            while (result.next()) {
                equipment.add(read(result));
            }
            return equipment;
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc danh sách thiết bị.", exception);
        }
    }

    public List<Equipment> search(String keyword) throws DatabaseAccessException {
        if (keyword == null || keyword.trim().isEmpty()) {
            return findAll();
        }
        String sql = "SELECT id, equipment_code, equipment_name, category, "
                + "description, status FROM equipment WHERE equipment_code LIKE ? "
                + "OR equipment_name LIKE ? OR category LIKE ? ORDER BY equipment_code";
        String pattern = "%" + keyword.trim() + "%";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pattern);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            try (ResultSet result = statement.executeQuery()) {
                List<Equipment> values = new ArrayList<>();
                while (result.next()) {
                    values.add(read(result));
                }
                return values;
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể tìm kiếm thiết bị.", exception);
        }
    }

    public Equipment create(Equipment equipment) throws DatabaseAccessException {
        String sql = "INSERT INTO equipment "
                + "(equipment_code, equipment_name, category, description, status) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, equipment);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL không trả khóa thiết bị.");
                }
                return new Equipment(
                        keys.getLong(1), equipment.equipmentCode(),
                        equipment.equipmentName(), equipment.category(),
                        equipment.description(), equipment.status());
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Không thể thêm thiết bị; hãy kiểm tra mã thiết bị không bị trùng.", exception);
        }
    }

    public void update(Equipment equipment) throws DatabaseAccessException {
        if (equipment.id() == null) {
            throw new DatabaseAccessException("Thiếu ID thiết bị để cập nhật.");
        }
        String sql = "UPDATE equipment SET equipment_code = ?, equipment_name = ?, "
                + "category = ?, description = ?, status = ? WHERE id = ?";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, equipment);
            statement.setLong(6, equipment.id());
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException("Thiết bị không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể cập nhật thiết bị.", exception);
        }
    }

    public void delete(long id) throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM equipment WHERE id = ? AND status <> 'BORROWED'")) {
            statement.setLong(1, id);
            if (statement.executeUpdate() != 1) {
                throw new DatabaseAccessException(
                        "Không thể xóa thiết bị đang được mượn hoặc không còn tồn tại.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Không thể xóa thiết bị đã có lịch sử mượn; hãy chuyển sang RETIRED.",
                    exception);
        }
    }

    private static void bind(PreparedStatement statement, Equipment equipment)
            throws SQLException {
        statement.setString(1, equipment.equipmentCode());
        statement.setString(2, equipment.equipmentName());
        statement.setString(3, equipment.category());
        statement.setString(4, equipment.description());
        statement.setString(5, equipment.status());
    }

    private static Equipment read(ResultSet result) throws SQLException {
        return new Equipment(
                result.getLong("id"), result.getString("equipment_code"),
                result.getString("equipment_name"), result.getString("category"),
                result.getString("description"), result.getString("status"));
    }
}
