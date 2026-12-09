package org.irccom.sqlite;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class JdbcConnection {

    private static final Logger LOGGER = LogManager.getLogger(JdbcConnection.class);
    private static Optional<Connection> connection = Optional.empty();

    // config.db (see ConfigLocation) holds saved IRC passwords and is never committed,
    // so the schema is created on first launch.
    private static final String[] SCHEMA = {
            "CREATE TABLE IF NOT EXISTS preference (\n"
                    + "    id    int not null constraint preference_pk primary key,\n"
                    + "    color text\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS server (\n"
                    + "    id   integer primary key,\n"
                    + "    name text not null,\n"
                    + "    ip   text not null,\n"
                    + "    port text not null\n"
                    + ")",
            "CREATE TABLE IF NOT EXISTS user (\n"
                    + "    id           int not null references server,\n"
                    + "    nickname     text,\n"
                    + "    alt_nickname text,\n"
                    + "    real_name    text,\n"
                    + "    username     text,\n"
                    + "    password     text,\n"
                    + "    channel      text\n"
                    + ")"
    };

    public static Optional<Connection> getConnection() {
        if (!connection.isPresent()) {
            String url = null;
            try {
                url = "jdbc:sqlite:" + ConfigLocation.databasePath();
                Connection conn = DriverManager.getConnection(url);
                createSchemaIfMissing(conn);
                connection = Optional.of(conn);
                LOGGER.info("Using database {}", url);
            } catch (SQLException | IOException ex) {
                LOGGER.error("Could not open the database {}", url, ex);
            }
        }

        return connection;
    }

    private static void createSchemaIfMissing(Connection conn) throws SQLException {
        try (Statement statement = conn.createStatement()) {
            for (String ddl : SCHEMA) {
                statement.execute(ddl);
            }
        }
    }
}
