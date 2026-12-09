package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Keeps passwords in the {@code user.password} column, in plain text. The user row must
 * exist before a password can be stored ({@link UserGenericDaoImpl} takes care of that).
 */
public class SqlitePasswordStore implements PasswordStore {

    private static final Logger logger = LogManager.getLogger(SqlitePasswordStore.class);

    private final Optional<Connection> connection;

    public SqlitePasswordStore() {
        this(JdbcConnection.getConnection());
    }

    SqlitePasswordStore(Optional<Connection> connection) {
        this.connection = connection;
    }

    @Override
    public Optional<String> getPassword(int serverId) {
        return connection.flatMap(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("SELECT password FROM user WHERE id = ?")) {
                statement.setInt(1, serverId);
                try (ResultSet rs = statement.executeQuery()) {
                    if (rs.next()) {
                        String password = rs.getString(1);
                        return password == null || password.isEmpty() ? Optional.empty() : Optional.of(password);
                    }
                }
            } catch (SQLException ex) {
                logger.error("Could not read the saved password for server {}", serverId, ex);
            }
            return Optional.empty();
        });
    }

    @Override
    public void setPassword(int serverId, String password) {
        String value = password == null || password.isEmpty() ? null : password;
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("UPDATE user SET password = ? WHERE id = ?")) {
                statement.setString(1, value);
                statement.setInt(2, serverId);
                statement.executeUpdate();
            } catch (SQLException ex) {
                logger.error("Could not store the password for server {}", serverId, ex);
            }
        });
    }

    @Override
    public void deletePassword(int serverId) {
        setPassword(serverId, null);
    }
}
