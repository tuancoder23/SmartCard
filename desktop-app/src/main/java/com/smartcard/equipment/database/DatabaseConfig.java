package com.smartcard.equipment.database;

import java.util.Map;

/** Runtime-only MySQL configuration; credentials never have source defaults. */
final class DatabaseConfig {

    private static final String URL_NAME = "SMARTCARD_DB_URL";
    private static final String USER_NAME = "SMARTCARD_DB_USER";
    private static final String PASSWORD_NAME = "SMARTCARD_DB_PASSWORD";

    private final String url;
    private final String user;
    private final String password;

    private DatabaseConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    static DatabaseConfig fromEnvironment() throws StudentRegistryException {
        return from(System.getenv());
    }

    static DatabaseConfig from(Map<String, String> environment)
            throws StudentRegistryException {
        String url = trimToNull(environment.get(URL_NAME));
        String user = trimToNull(environment.get(USER_NAME));
        String password = environment.get(PASSWORD_NAME);
        if (url == null || user == null || password == null) {
            throw new StudentRegistryException(
                    "Thiếu cấu hình MySQL: SMARTCARD_DB_URL, "
                            + "SMARTCARD_DB_USER và SMARTCARD_DB_PASSWORD.");
        }
        if (!url.startsWith("jdbc:mysql://")) {
            throw new StudentRegistryException(
                    "SMARTCARD_DB_URL phải là JDBC URL của MySQL.");
        }
        return new DatabaseConfig(url, user, password);
    }

    String getUrl() {
        return url;
    }

    String getUser() {
        return user;
    }

    String getPassword() {
        return password;
    }

    private static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
