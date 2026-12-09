package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.chat.IgnoreList;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ignore lists per server in the {@code ignore_list} table.
 */
public class SqliteIgnoreStore implements IgnoreList.Store {

    private static final Logger logger = LogManager.getLogger(SqliteIgnoreStore.class);

    private final Optional<Connection> connection;

    public SqliteIgnoreStore() {
        this(JdbcConnection.getConnection());
    }

    public SqliteIgnoreStore(Optional<Connection> connection) {
        this.connection = connection;
    }

    @Override
    public List<String> load(int serverId) {
        List<String> nicks = new ArrayList<>();
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT nick FROM ignore_list WHERE server_id = ? ORDER BY nick_key")) {
                statement.setInt(1, serverId);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        nicks.add(rs.getString(1));
                    }
                }
            } catch (SQLException e) {
                logger.error("Could not load the ignore list of server {}", serverId, e);
            }
        });
        return nicks;
    }

    @Override
    public void add(int serverId, String nick) {
        update("INSERT OR IGNORE INTO ignore_list(server_id, nick_key, nick) VALUES (?, ?, ?)", serverId, nick, true);
    }

    @Override
    public void remove(int serverId, String nick) {
        update("DELETE FROM ignore_list WHERE server_id = ? AND nick_key = ?", serverId, nick, false);
    }

    /** Removes a deleted server's ignore list. */
    public void deleteServer(int serverId) {
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("DELETE FROM ignore_list WHERE server_id = ?")) {
                statement.setInt(1, serverId);
                statement.executeUpdate();
            } catch (SQLException e) {
                logger.error("Could not delete the ignore list of server {}", serverId, e);
            }
        });
    }

    private void update(String sql, int serverId, String nick, boolean withNick) {
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setInt(1, serverId);
                statement.setString(2, nick.trim().toLowerCase(Locale.ROOT));
                if (withNick) {
                    statement.setString(3, nick.trim());
                }
                statement.executeUpdate();
            } catch (SQLException e) {
                logger.error("Could not update the ignore list of server {}", serverId, e);
            }
        });
    }
}
