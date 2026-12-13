package com.smartcard.equipment.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Injectable JDBC connection boundary used by repositories and integration tests. */
@FunctionalInterface
public interface ConnectionFactory {

    Connection open() throws SQLException;

    static ConnectionFactory runtime() {
        return () -> {
            try {
                DatabaseConfig config = DatabaseConfig.fromEnvironment();
                return DriverManager.getConnection(
                        config.getUrl(), config.getUser(), config.getPassword());
            } catch (StudentRegistryException exception) {
                throw new SQLException(exception.getMessage(), exception);
            }
        };
    }
}
