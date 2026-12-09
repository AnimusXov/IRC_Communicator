package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Single shared connection to config.db (see {@link ConfigLocation}). The file holds
 * saved IRC passwords and is never committed, so the schema is created on first launch
 * and upgraded by {@link SchemaMigration}.
 */
public class JdbcConnection {

    private static final Logger LOGGER = LogManager.getLogger(JdbcConnection.class);
    private static Optional<Connection> connection = Optional.empty();

    public static synchronized Optional<Connection> getConnection() {
        if (!connection.isPresent()) {
            String url = null;
            try {
                url = "jdbc:sqlite:" + ConfigLocation.databasePath();
                Connection conn = DriverManager.getConnection(url);
                SchemaMigration.migrate(conn);
                connection = Optional.of(conn);
                LOGGER.info("Using database {}", url);
            } catch (SQLException | IOException ex) {
                LOGGER.error("Could not open the database {}", url, ex);
            }
        }

        return connection;
    }
}
