package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.passwords.PasswordStore;
import org.irccom.passwords.Passwords;
import org.irccom.sqlite.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

/**
 * User settings per server (user.id = server.id). The password is never read or written
 * here directly: it goes through {@link PasswordStore}. When saving, a null or empty
 * password means "keep the stored one"; {@link User#isClearPassword()} removes it.
 */
public class UserGenericDaoImpl implements GenericDao<User, Integer> {
    private static final Logger logger = LogManager.getLogger(UserGenericDaoImpl.class);
    private final Optional<Connection> connection;
    private final PasswordStore passwords;

    public UserGenericDaoImpl() {
        this(JdbcConnection.getConnection(), Passwords.get().store());
    }

    UserGenericDaoImpl(Optional<Connection> connection, PasswordStore passwords) {
        this.connection = connection;
        this.passwords = passwords;
    }

    @Override
    public Optional<Integer> getId() {
        return Optional.empty();
    }

    private User read(ResultSet resultSet) throws SQLException {
        int id = resultSet.getInt("id");
        User user = new User(id, resultSet.getString("nickname"), resultSet.getString("alt_nickname"),
                resultSet.getString("real_name"), resultSet.getString("username"), null,
                resultSet.getString("channel"));
        user.setAuthMethod(AuthMethod.fromStored(resultSet.getString("auth_method")));
        user.setPassword(passwords.getPassword(id).orElse(null));
        return user;
    }

    @Override
    public Optional<User> get(int id) {
        return connection.flatMap(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(
                    "SELECT id, nickname, alt_nickname, real_name, username, channel, auth_method FROM user WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet resultSet = statement.executeQuery()) {
                    if (resultSet.next()) {
                        logger.debug("Loaded user settings for server {}", id);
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
    public Collection<User> getAll() {
        Collection<User> users = new ArrayList<>();
        connection.ifPresent(conn -> {
            try (Statement statement = conn.createStatement();
                 ResultSet resultSet = statement.executeQuery(
                         "SELECT id, nickname, alt_nickname, real_name, username, channel, auth_method FROM user")) {
                while (resultSet.next()) {
                    users.add(read(resultSet));
                }
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
        return users;
    }

    @Override
    public Optional<Integer> save(User user) {
        User nonNull = Objects.requireNonNull(user, "Użytkownik posiada puste wartości");
        String sql = "INSERT INTO user(id, nickname, alt_nickname, real_name, username, channel, auth_method) "
                + "VALUES(?, ?, ?, ?, ?, ?, ?)";
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setInt(1, nonNull.getId());
                statement.setString(2, nonNull.getNickname());
                statement.setString(3, nonNull.getAlt_nickname());
                statement.setString(4, nonNull.getRealname());
                statement.setString(5, nonNull.getUsername());
                statement.setString(6, nonNull.getChannels());
                statement.setString(7, nonNull.getAuthMethod().name());
                int rows = statement.executeUpdate();
                logger.info("Saved user settings for server {} ({} row(s))", nonNull.getId(), rows);
            } catch (SQLException ex) {
                logger.error("Database error", ex);
                return;
            }
            storePassword(nonNull);
        });
        return Optional.empty();
    }

    @Override
    public void update(User user) {
        User nonNull = Objects.requireNonNull(user, "Aktualizowany użytkownik jest pusty");
        String sql = "UPDATE user SET nickname = ?, alt_nickname = ?, real_name = ?, username = ?, channel = ?, "
                + "auth_method = ? WHERE id = ?";
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                statement.setString(1, nonNull.getNickname());
                statement.setString(2, nonNull.getAlt_nickname());
                statement.setString(3, nonNull.getRealname());
                statement.setString(4, nonNull.getUsername());
                statement.setString(5, nonNull.getChannels());
                statement.setString(6, nonNull.getAuthMethod().name());
                statement.setInt(7, nonNull.getId());
                int rows = statement.executeUpdate();
                logger.info("Updated user settings for server {} ({} row(s))", nonNull.getId(), rows);
            } catch (SQLException ex) {
                logger.error("Database error", ex);
                return;
            }
            storePassword(nonNull);
        });
    }

    private void storePassword(User user) {
        if (user.isClearPassword()) {
            passwords.deletePassword(user.getId());
        } else if (user.getPassword() != null && !user.getPassword().isEmpty()) {
            passwords.setPassword(user.getId(), user.getPassword());
        }
    }

    @Override
    public void delete(User user) {
        User nonNull = Objects.requireNonNull(user, "Usuwany użytkownik nie istnieje");
        passwords.deletePassword(nonNull.getId());
        connection.ifPresent(conn -> {
            try (PreparedStatement statement = conn.prepareStatement("DELETE FROM user WHERE id = ?")) {
                statement.setInt(1, nonNull.getId());
                int rows = statement.executeUpdate();
                logger.info("Deleted user settings for server {} ({} row(s))", nonNull.getId(), rows);
            } catch (SQLException ex) {
                logger.error("Database error", ex);
            }
        });
    }
}
