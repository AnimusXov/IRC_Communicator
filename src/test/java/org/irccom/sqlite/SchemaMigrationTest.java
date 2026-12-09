package org.irccom.sqlite;

import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaMigrationTest {

    private Connection conn;

    @BeforeEach
    void open() throws Exception {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
    }

    @AfterEach
    void close() throws Exception {
        conn.close();
    }

    @Test
    void upgradesOldSchemaAndKeepsTlsByPort() throws Exception {
        try (Statement st = conn.createStatement()) {
            st.execute("create table server(id integer primary key, name text not null, ip text not null, port text not null)");
            st.execute("create table user(id int not null references server, nickname text, alt_nickname text, "
                    + "real_name text, username text, password text, channel text)");
            st.execute("insert into server values (1, 'tls', 'a', '6697'), (2, 'plain', 'b', '6667')");
            st.execute("insert into user(id, nickname, password) values (1, 'kot', 'pw'), (0, 'orphan', 'x')");
        }

        SchemaMigration.migrate(conn);
        SchemaMigration.migrate(conn); // idempotent

        assertTrue(SchemaMigration.columns(conn, "server").contains("secure"));
        assertTrue(SchemaMigration.columns(conn, "user").contains("auth_method"));
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("select id, secure from server order by id")) {
            rs.next();
            assertEquals(1, rs.getInt("secure"));
            rs.next();
            assertEquals(0, rs.getInt("secure"));
        }

        UserGenericDaoImpl users = new UserGenericDaoImpl(Optional.of(conn), new SqlitePasswordStore(Optional.of(conn)));
        User kot = users.get(1).orElseThrow();
        assertEquals("pw", kot.getPassword());
        assertEquals(AuthMethod.SERVER_PASSWORD, kot.getAuthMethod());
        assertFalse(users.get(0).isPresent(), "orphaned row removed");
    }

    @Test
    void freshSchemaRoundTripsServerAndUserThroughPasswordStore() throws Exception {
        SchemaMigration.migrate(conn);
        ServerGenericDaoImpl servers = new ServerGenericDaoImpl(Optional.of(conn));
        int id = servers.save(new Server(0, "Libera", "irc.libera.chat", "6667", true)).orElseThrow();
        assertTrue(servers.get(id).orElseThrow().isSecure());

        SqlitePasswordStore store = new SqlitePasswordStore(Optional.of(conn));
        UserGenericDaoImpl users = new UserGenericDaoImpl(Optional.of(conn), store);
        User user = new User(id, "kot", "kot_", "Kot", "kot", "secret", "#java");
        user.setAuthMethod(AuthMethod.SASL_PLAIN);
        users.save(user);

        assertEquals(Optional.of("secret"), store.getPassword(id));
        User loaded = users.get(id).orElseThrow();
        assertEquals(AuthMethod.SASL_PLAIN, loaded.getAuthMethod());
        assertEquals("secret", loaded.getPassword());

        loaded.setPassword("");
        users.update(loaded);
        assertFalse(store.getPassword(id).isPresent(), "empty password removes it");
    }

    @Test
    void unknownStoredAuthMethodMeansServerPassword() {
        assertEquals(AuthMethod.SERVER_PASSWORD, AuthMethod.fromStored(null));
        assertEquals(AuthMethod.SERVER_PASSWORD, AuthMethod.fromStored("bogus"));
        assertEquals(AuthMethod.NICKSERV, AuthMethod.fromStored("nickserv"));
    }
}
