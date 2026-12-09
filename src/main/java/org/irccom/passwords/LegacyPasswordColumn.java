package org.irccom.passwords;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The old {@code user.password} column, where earlier versions kept passwords in plain
 * text. Only read and cleared (set to NULL), never written.
 */
public class LegacyPasswordColumn {

    private static final Logger logger = LogManager.getLogger(LegacyPasswordColumn.class);

    private final Optional<Connection> connection;

    public LegacyPasswordColumn(Optional<Connection> connection) {
        this.connection = connection;
    }

    public Map<Integer, String> readAll() {
        Map<Integer, String> result = new LinkedHashMap<>();
        connection.ifPresent(conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet rs = statement.executeQuery(
                         "SELECT id, password FROM user WHERE password IS NOT NULL AND password <> ''")) {
                while (rs.next()) {
                    result.put(rs.getInt(1), rs.getString(2));
                }
            } catch (SQLException e) {
                logger.error("Could not read the old password column", e);
            }
        });
        return result;
    }

    public Optional<String> read(int serverId) {
        return Optional.ofNullable(readAll().get(serverId));
    }

    public int count() {
        return readAll().size();
    }

    public void clear(int serverId) {
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("UPDATE user SET password = NULL WHERE id = ?")) {
                statement.setInt(1, serverId);
                statement.executeUpdate();
            } catch (SQLException e) {
                logger.error("Could not clear the old password of server {}", serverId, e);
            }
        });
    }

    public void clearAll() {
        connection.ifPresent(conn -> {
            try (Statement statement = conn.createStatement()) {
                int rows = statement.executeUpdate("UPDATE user SET password = NULL WHERE password IS NOT NULL");
                logger.info("Removed {} plain-text password(s) from the database", rows);
            } catch (SQLException e) {
                logger.error("Could not clear the old password column", e);
            }
        });
    }
}
