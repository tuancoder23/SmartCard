package com.smartcard.equipment.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Verifies that the runtime database has reached the schema required by Task 07. */
public final class DatabaseHealthService {

    private final ConnectionFactory connections;

    public DatabaseHealthService() {
        this(ConnectionFactory.runtime());
    }

    public DatabaseHealthService(ConnectionFactory connections) {
        this.connections = connections;
    }

    public void requireTask07Schema() throws DatabaseAccessException {
        String sql = "SELECT COALESCE(MAX(CAST(version AS UNSIGNED)), 0) "
                + "FROM flyway_schema_history WHERE success = 1";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            result.next();
            if (result.getInt(1) < 4) {
                throw new DatabaseAccessException(
                        "Schema MySQL chưa ở version 4; hãy chạy mvn flyway:migrate.");
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Chưa tìm thấy Flyway schema Task 07; hãy chạy mvn flyway:migrate.",
                    exception);
        }
    }

    public void requireTask08Schema() throws DatabaseAccessException {
        String sql = "SELECT COALESCE(MAX(CAST(version AS UNSIGNED)), 0) "
                + "FROM flyway_schema_history WHERE success = 1";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            result.next();
            if (result.getInt(1) < 6) throw new DatabaseAccessException(
                    "Schema MySQL chưa ở version 6; hãy chạy mvn flyway:migrate.");
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Chưa tìm thấy Flyway schema Task 08; hãy chạy mvn flyway:migrate.", exception);
        }
    }

    public void requireTask09Schema() throws DatabaseAccessException {
        String sql = "SELECT COALESCE(MAX(CAST(version AS UNSIGNED)), 0) "
                + "FROM flyway_schema_history WHERE success = 1";
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet result = statement.executeQuery()) {
            result.next();
            if (result.getInt(1) < 7) throw new DatabaseAccessException(
                    "Schema MySQL chưa ở version 7; hãy chạy mvn flyway:migrate.");
        } catch (SQLException exception) {
            throw new DatabaseAccessException(
                    "Chưa tìm thấy Flyway schema Task 09; hãy chạy mvn flyway:migrate.", exception);
        }
    }
}
