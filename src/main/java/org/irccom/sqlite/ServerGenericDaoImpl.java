package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.sqlite.model.Server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

public class ServerGenericDaoImpl implements GenericDao<Server, Integer> {
    private static final Logger logger = LogManager.getLogger(ServerGenericDaoImpl.class);
    public Optional<Integer> lastGeneratedId = Optional.empty();
    private final Optional<Connection> connection;

    public ServerGenericDaoImpl() {
        this(JdbcConnection.getConnection());
    }

    ServerGenericDaoImpl(Optional<Connection> connection) {
        this.connection = connection;
    }

    public Optional<Integer> getId() {
        return lastGeneratedId;
    }

    private static Server read(ResultSet resultSet) throws SQLException {
        return new Server(resultSet.getInt("id"), resultSet.getString("name"), resultSet.getString("ip"),
                resultSet.getString("port"), resultSet.getInt("secure") != 0);
    }

    @Override
    public Optional<Server> get(int id) {
        return connection.flatMap(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("SELECT * FROM server WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet resultSet = statement.executeQuery()) {
                    if (resultSet.next()) {
                        logger.debug("Loaded server {} from database", id);
                        return Optional.of(read(resultSet));
                    }
                }
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
            return Optional.empty();
        });
    }

    @Override
    public Collection<Server> getAll() {
        Collection<Server> servers = new ArrayList<>();
        connection.ifPresent(conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT * FROM server")) {
                while (resultSet.next()) {
                    servers.add(read(resultSet));
                }
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
        return servers;
    }

    /** Returns an existing server that {@code server} would duplicate, see {@link Server#conflictsWith}. */
    public Optional<Server> findConflict(Server server) {
        return getAll().stream().filter(server::conflictsWith).findFirst();
    }

    @Override
    public Optional<Integer> save(Server server) {
        Server nonNull = Objects.requireNonNull(server, "Serwer posiada puste wartości");
        String sql = "INSERT INTO server(name, ip, port, secure) VALUES(?, ?, ?, ?)";

        Optional<Integer> generated = connection.flatMap(conn -> {
            Optional<Integer> generatedId = Optional.empty();
            try (PreparedStatement statement = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, nonNull.getName());
                statement.setString(2, nonNull.getIp());
                statement.setString(3, nonNull.getPort());
                statement.setInt(4, nonNull.isSecure() ? 1 : 0);
                if (statement.executeUpdate() > 0) {
                    try (ResultSet resultSet = statement.getGeneratedKeys()) {
                        if (resultSet.next()) {
                            generatedId = Optional.of(resultSet.getInt(1));
                        }
                    }
                }
                logger.info("Saved server '{}' with id {}", nonNull.getName(), generatedId.orElse(null));
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
            return generatedId;
        });
        lastGeneratedId = generated;
        return generated;
    }

    @Override
    public void update(Server server) {
        Server nonNull = Objects.requireNonNull(server, "Aktualizowany serwer jest pusty");
        String sql = "UPDATE server SET name = ?, ip = ?, port = ?, secure = ? WHERE id = ?";
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setString(1, nonNull.getName());
                statement.setString(2, nonNull.getIp());
                statement.setString(3, nonNull.getPort());
                statement.setInt(4, nonNull.isSecure() ? 1 : 0);
                statement.setInt(5, nonNull.getId());
                int rows = statement.executeUpdate();
                logger.info("Updated server {} ({} row(s))", nonNull.getId(), rows);
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
    }

    @Override
    public void delete(Server server) {
        Server nonNull = Objects.requireNonNull(server, "Usuwany serwer nie istnieje");
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("DELETE FROM server WHERE id = ?")) {
                statement.setInt(1, nonNull.getId());
                int rows = statement.executeUpdate();
                logger.info("Deleted server {} ({} row(s))", nonNull.getId(), rows);
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
    }
}
