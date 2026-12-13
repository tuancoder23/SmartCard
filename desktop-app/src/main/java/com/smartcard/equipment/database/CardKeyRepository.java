package com.smartcard.equipment.database;

import com.smartcard.equipment.security.CardTrustException;
import com.smartcard.equipment.security.CardTrustStore;
import com.smartcard.equipment.security.RsaCardIdentity;
import com.smartcard.equipment.security.TrustedCardKey;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** MySQL trust store for issued RSA public keys and authentication audit. */
public final class CardKeyRepository implements CardTrustStore {

    private static final String FIND_SQL =
            "SELECT id, card_id, rsa_modulus, rsa_exponent, "
                    + "public_key_fingerprint, key_status "
                    + "FROM trusted_card_keys WHERE public_key_fingerprint = ?";
    private static final String LOCK_SQL =
            "SELECT id, card_id, rsa_modulus, rsa_exponent, "
                    + "public_key_fingerprint, key_status "
                    + "FROM trusted_card_keys "
                    + "WHERE card_id = ? OR public_key_fingerprint = ? FOR UPDATE";
    private static final String INSERT_KEY_SQL =
            "INSERT INTO trusted_card_keys "
                    + "(card_id, key_version, rsa_modulus, rsa_exponent, "
                    + "public_key_fingerprint, key_status) "
                    + "VALUES (?, 1, ?, ?, ?, 'ACTIVE')";
    private static final String ENSURE_CARD_SQL =
            "INSERT INTO cards (card_uid, status) VALUES (?, 'ACTIVE') "
                    + "ON DUPLICATE KEY UPDATE card_uid = VALUES(card_uid)";
    private static final String INSERT_AUDIT_SQL =
            "INSERT INTO card_auth_audit "
                    + "(rsa_key_id, observed_fingerprint, result, failure_code, "
                    + "reader_name, correlation_id) VALUES (?, ?, ?, ?, ?, ?)";
    private static final String REVOKE_SQL =
            "UPDATE trusted_card_keys SET key_status = 'REVOKED', "
                    + "revoked_at = CURRENT_TIMESTAMP(6) "
                    + "WHERE public_key_fingerprint = ? AND key_status = 'ACTIVE'";

    @Override
    public TrustedCardKey findByFingerprint(byte[] fingerprint)
            throws CardTrustException {
        requireLength(fingerprint, 32, "Fingerprint");
        DatabaseConfig config = databaseConfig();
        try (Connection connection = DriverManager.getConnection(
                config.getUrl(), config.getUser(), config.getPassword());
                PreparedStatement statement = connection.prepareStatement(FIND_SQL)) {
            statement.setBytes(1, fingerprint);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                TrustedCardKey key = readKey(result);
                if (result.next()) {
                    throw new CardTrustException(
                            "MySQL chứa nhiều RSA key cùng fingerprint.");
                }
                return key;
            }
        } catch (SQLException exception) {
            throw new CardTrustException(
                    "Không thể đọc RSA trust store từ MySQL.", exception);
        }
    }

    @Override
    public void enroll(RsaCardIdentity identity) throws CardTrustException {
        if (identity == null) {
            throw new CardTrustException("Không có RSA identity để phát hành.");
        }
        DatabaseConfig config = databaseConfig();
        Connection connection = null;
        try {
            connection = DriverManager.getConnection(
                    config.getUrl(), config.getUser(), config.getPassword());
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);

            try (PreparedStatement statement = connection.prepareStatement(ENSURE_CARD_SQL)) {
                statement.setBytes(1, identity.getCardId());
                statement.executeUpdate();
            }

            TrustedCardKey existing = null;
            try (PreparedStatement statement = connection.prepareStatement(LOCK_SQL)) {
                statement.setBytes(1, identity.getCardId());
                statement.setBytes(2, identity.getFingerprint());
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        TrustedCardKey candidate = readKey(result);
                        if (existing != null) {
                            throw new CardTrustException(
                                    "Card ID hoặc fingerprint đã thuộc RSA key khác.");
                        }
                        existing = candidate;
                    }
                }
            }

            if (existing != null) {
                if (!existing.matches(identity)) {
                    throw new CardTrustException(
                            "Card ID hoặc fingerprint đã thuộc RSA key khác.");
                }
                if (!existing.isActive()) {
                    throw new CardTrustException(
                            "RSA key đã bị thu hồi; không tự động kích hoạt lại.");
                }
            } else {
                try (PreparedStatement statement =
                        connection.prepareStatement(INSERT_KEY_SQL)) {
                    statement.setBytes(1, identity.getCardId());
                    statement.setBytes(2, identity.getModulus());
                    statement.setBytes(3, identity.getExponent());
                    statement.setBytes(4, identity.getFingerprint());
                    statement.executeUpdate();
                }
            }
            connection.commit();
        } catch (CardTrustException exception) {
            rollback(connection);
            throw exception;
        } catch (SQLException exception) {
            rollback(connection);
            throw new CardTrustException(
                    "Không thể phát hành RSA public key trong MySQL.", exception);
        } finally {
            close(connection);
        }
    }

    @Override
    public void recordAuthentication(
            RsaCardIdentity identity,
            Long trustedKeyId,
            String result,
            String failureCode,
            String readerName) throws CardTrustException {
        if (identity == null) {
            throw new CardTrustException("Không có RSA identity để ghi audit.");
        }
        if (!"SUCCESS".equals(result) && !"REJECTED".equals(result)) {
            throw new CardTrustException("Kết quả audit RSA không hợp lệ.");
        }
        DatabaseConfig config = databaseConfig();
        try (Connection connection = DriverManager.getConnection(
                config.getUrl(), config.getUser(), config.getPassword());
                PreparedStatement statement =
                        connection.prepareStatement(INSERT_AUDIT_SQL)) {
            if (trustedKeyId == null) {
                statement.setNull(1, java.sql.Types.BIGINT);
            } else {
                statement.setLong(1, trustedKeyId);
            }
            statement.setBytes(2, identity.getFingerprint());
            statement.setString(3, result);
            statement.setString(4, failureCode);
            statement.setString(5, trimReaderName(readerName));
            statement.setString(6, UUID.randomUUID().toString());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new CardTrustException(
                    "Không thể ghi audit xác thực RSA vào MySQL.", exception);
        }
    }

    public void revoke(byte[] fingerprint) throws CardTrustException {
        requireLength(fingerprint, 32, "Fingerprint");
        DatabaseConfig config = databaseConfig();
        try (Connection connection = DriverManager.getConnection(
                config.getUrl(), config.getUser(), config.getPassword());
                PreparedStatement statement = connection.prepareStatement(REVOKE_SQL)) {
            statement.setBytes(1, fingerprint);
            if (statement.executeUpdate() != 1) {
                throw new CardTrustException(
                        "Không tìm thấy RSA key ACTIVE tương ứng để thu hồi.");
            }
        } catch (SQLException exception) {
            throw new CardTrustException(
                    "Không thể thu hồi RSA key trong MySQL.", exception);
        }
    }

    private static TrustedCardKey readKey(ResultSet result) throws SQLException {
        return new TrustedCardKey(
                result.getLong("id"),
                result.getBytes("card_id"),
                result.getBytes("rsa_modulus"),
                result.getBytes("rsa_exponent"),
                result.getBytes("public_key_fingerprint"),
                result.getString("key_status"));
    }

    private static DatabaseConfig databaseConfig() throws CardTrustException {
        try {
            return DatabaseConfig.fromEnvironment();
        } catch (StudentRegistryException exception) {
            throw new CardTrustException(exception.getMessage(), exception);
        }
    }

    private static void requireLength(byte[] value, int length, String field)
            throws CardTrustException {
        if (value == null || value.length != length) {
            throw new CardTrustException(field + " phải có đúng " + length + " byte.");
        }
    }

    private static String trimReaderName(String readerName) {
        if (readerName == null) {
            return null;
        }
        String trimmed = readerName.trim();
        return trimmed.length() <= 255 ? trimmed : trimmed.substring(0, 255);
    }

    private static void rollback(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Preserve the original failure.
        }
    }

    private static void close(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Best effort close after commit/rollback.
        }
    }
}
