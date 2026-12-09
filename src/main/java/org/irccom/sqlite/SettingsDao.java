package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Simple key/value application settings in the {@code setting} table.
 */
public class SettingsDao {

    private static final Logger logger = LogManager.getLogger(SettingsDao.class);

    private final Optional<Connection> connection;

    public SettingsDao() {
        this(JdbcConnection.getConnection());
    }

    public SettingsDao(Optional<Connection> connection) {
        this.connection = connection;
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        return get(key).map(Boolean::parseBoolean).orElse(defaultValue);
    }

    public void setBoolean(String key, boolean value) {
        set(key, Boolean.toString(value));
    }

    public Optional<String> get(String key) {
        return connection.flatMap(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("SELECT value FROM setting WHERE key = ?")) {
                statement.setString(1, key);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
                }
            } catch (SQLException e) {
                logger.error("Could not read setting {}", key, e);
                return Optional.empty();
            }
        });
    }

    public void set(String key, String value) {
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "INSERT INTO setting(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
                statement.setString(1, key);
                statement.setString(2, value);
                statement.executeUpdate();
            } catch (SQLException e) {
                logger.error("Could not save setting {}", key, e);
            }
        });
    }
}
