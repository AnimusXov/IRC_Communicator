package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Creates the config.db schema and upgrades databases written by older versions.
 * Every step is idempotent, so it runs on every start.
 */
public final class SchemaMigration {

    private static final Logger logger = LogManager.getLogger(SchemaMigration.class);

    private static final String[] TABLES = {
            "CREATE TABLE IF NOT EXISTS preference (\n"
                    + "    id    int not null constraint preference_pk primary key,\n"
                    + "    color text\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS server (\n"
                    + "    id     integer primary key,\n"
                    + "    name   text not null,\n"
                    + "    ip     text not null,\n"
                    + "    port   text not null,\n"
                    + "    secure integer not null default 1\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS user (\n"
                    + "    id           int not null references server,\n"
                    + "    nickname     text,\n"
                    + "    alt_nickname text,\n"
                    + "    real_name    text,\n"
                    + "    username     text,\n"
                    + "    password     text,\n"
                    + "    channel      text,\n"
                    + "    auth_method  text not null default 'SERVER_PASSWORD'\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS ignore_list (\n"
                    + "    server_id int  not null references server,\n"
                    + "    nick_key  text not null,\n"
                    + "    nick      text not null,\n"
                    + "    primary key (server_id, nick_key)\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS setting (\n"
                    + "    key   text primary key,\n"
                    + "    value text\n"
                    + ")"
    };

    private SchemaMigration() {
    }

    public static void migrate(Connection conn) throws SQLException {
        try (Statement statement = conn.createStatement()) {
            for (String ddl : TABLES) {
                statement.execute(ddl);
            }
            if (!columns(conn, "server").contains("secure")) {
                // older versions chose TLS by port: keep that behaviour for existing servers
                statement.execute("ALTER TABLE server ADD COLUMN secure integer not null default 0");
                statement.executeUpdate("UPDATE server SET secure = CASE WHEN trim(port) = '6697' THEN 1 ELSE 0 END");
                logger.info("Added the TLS column to the server table");
            }
            if (!columns(conn, "user").contains("auth_method")) {
                // the saved password used to be sent as the server password
                statement.execute("ALTER TABLE user ADD COLUMN auth_method text not null default 'SERVER_PASSWORD'");
                logger.info("Added the login method column to the user table");
            }
        }
        cleanUpUserRows(conn);
    }

    static Set<String> columns(Connection conn, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        try (Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                names.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }

    /*
     * Each server has at most one user row (user.id = server.id). Older versions could
     * leave rows behind: user settings saved with id 0, and rows of deleted servers.
     * Since server ids can be reused, such a row (with its saved password) could later
     * attach itself to a new server, so orphans are removed, duplicates collapsed to
     * the newest row, and a unique index keeps it that way.
     */
    private static void cleanUpUserRows(Connection conn) {
        try (Statement statement = conn.createStatement()) {
            int orphans = statement.executeUpdate("DELETE FROM user WHERE id NOT IN (SELECT id FROM server)");
            statement.executeUpdate("DELETE FROM ignore_list WHERE server_id NOT IN (SELECT id FROM server)");
            int duplicates = statement.executeUpdate(
                    "DELETE FROM user WHERE rowid NOT IN (SELECT MAX(rowid) FROM user GROUP BY id)");
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS user_id_unique ON user (id)");
            if (orphans > 0 || duplicates > 0) {
                logger.info("Removed {} orphaned and {} duplicate user row(s)", orphans, duplicates);
            }
        } catch (SQLException ex) {
            logger.warn("Could not clean up user rows", ex);
        }
    }
}
