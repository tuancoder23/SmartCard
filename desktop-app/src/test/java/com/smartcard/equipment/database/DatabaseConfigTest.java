package com.smartcard.equipment.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DatabaseConfigTest {

    @Test
    void requiresAllRuntimeSettings() {
        assertThrows(
                StudentRegistryException.class,
                () -> DatabaseConfig.from(Map.of()));
    }

    @Test
    void acceptsMySqlJdbcConfigurationWithoutSourceDefaults() throws Exception {
        Map<String, String> environment = new HashMap<>();
        environment.put("SMARTCARD_DB_URL", "jdbc:mysql://localhost:3306/smartcard");
        environment.put("SMARTCARD_DB_USER", "runtime_user");
        environment.put("SMARTCARD_DB_PASSWORD", "");

        DatabaseConfig config = DatabaseConfig.from(environment);

        assertEquals("jdbc:mysql://localhost:3306/smartcard", config.getUrl());
        assertEquals("runtime_user", config.getUser());
        assertEquals("", config.getPassword());
    }
}
