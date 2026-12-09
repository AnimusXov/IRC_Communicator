package org.irccom.sqlite;

import org.irccom.sqlite.model.Server;

import java.sql.*;
import java.util.*;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class ServerGenericDaoImpl implements GenericDao<Server, Integer> {
    private static final Logger logger = LogManager.getLogger(ServerGenericDaoImpl.class);
    public Optional<Integer> lastGeneratedId;
    private final Optional<Connection> connection;

    public ServerGenericDaoImpl() {
        this.connection = JdbcConnection.getConnection();
    }

    public Optional<Integer> getId() {
        return lastGeneratedId;
    }

    @Override
    public Optional<Server> get(int id) {
        return connection.flatMap(conn -> {
            Optional<Server> server = Optional.empty();
            String sql = "SELECT * FROM server WHERE id = ?";

            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setInt(1, id);
                try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    String name = resultSet.getString("name");
                    String ip = resultSet.getString("ip");
                    String port = resultSet.getString("port");

                    server = Optional.of(new Server(id, name, ip, port));

                    logger.debug("Loaded server {} from database", id);
                }
                }
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }

            return server;
        });
    }

    @Override
    public Collection<Server> getAll() {
        Collection<Server> customers = new ArrayList<>();
        String sql = "SELECT * FROM server";

        connection.ifPresent(conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet resultSet = statement.executeQuery(sql)) {

                while (resultSet.next()) {
                    int id = resultSet.getInt("id");
                    String name = resultSet.getString("name");
                    String ip = resultSet.getString("ip");
                    String port = resultSet.getString("port");

                    Server server = new Server(id, name, ip, port);

                    customers.add(server);

                    logger.debug("Loaded server {} from database", id);
                }

            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });

        return customers;
    }

    /** Returns an existing server that {@code server} would duplicate, see {@link Server#conflictsWith}. */
    public Optional<Server> findConflict(Server server) {
        return getAll().stream().filter(server::conflictsWith).findFirst();
    }

    @Override
    public Optional<Integer> save(Server customer) {
        String message = "Serwer posiada puste wartości";
        Server nonNullCustomer = Objects.requireNonNull(customer, message);
        String sql = "INSERT INTO "
                + "server(name, ip, port) "
                + "VALUES(?, ?, ?)";

        return connection.flatMap(conn -> {
            Optional<Integer> generatedId = Optional.empty();

            try (PreparedStatement statement = conn.prepareStatement(sql,
                    Statement.RETURN_GENERATED_KEYS)) {

                statement.setString(1, nonNullCustomer.getName());
                statement.setString(2, nonNullCustomer.getIp());
                statement.setString(3, nonNullCustomer.getPort());

                int numberOfInsertedRows = statement.executeUpdate();

                // Get the automatically generated ID
                if (numberOfInsertedRows > 0) {
                    try (ResultSet resultSet = statement.getGeneratedKeys()) {
                        if (resultSet.next()) {
                            generatedId = Optional.of(resultSet.getInt(1));
                        }
                    }
                }

                logger.info("Saved server '{}' with id {}", nonNullCustomer.getName(), generatedId.orElse(null));
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
            lastGeneratedId = generatedId;
            return generatedId;
        });
    }

    @Override
    public void update(Server server) {
        String message = "Aktualizowany serwer jest pusty";
        Server nonNullCustomer = Objects.requireNonNull(server, message);
        String sql = "UPDATE server "
                + "SET "
                + "name = ?, "
                + "ip = ?, "
                + "port = ? "
                + "WHERE "
                + "id = ?";

        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {

                statement.setString(1, nonNullCustomer.getName());
                statement.setString(2, nonNullCustomer.getIp());
                statement.setString(3, nonNullCustomer.getPort());
                statement.setInt(4, nonNullCustomer.getId());

                int numberOfUpdatedRows = statement.executeUpdate();

                logger.info("Updated server {} ({} row(s))", nonNullCustomer.getId(), numberOfUpdatedRows);

            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
    }

    @Override
    public void delete(Server server) {
        String message = "Usuwany serwer nie istnieje";
        Server nonNullCustomer = Objects.requireNonNull(server, message);
        String sql = "DELETE FROM server WHERE id = ?";

        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {

                statement.setInt(1, nonNullCustomer.getId());

                int numberOfDeletedRows = statement.executeUpdate();

                logger.info("Deleted server {} ({} row(s))", nonNullCustomer.getId(), numberOfDeletedRows);

            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
    }

}
