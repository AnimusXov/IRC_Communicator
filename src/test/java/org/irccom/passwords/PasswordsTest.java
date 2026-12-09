package org.irccom.passwords;

import org.irccom.sqlite.SchemaMigration;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordsTest {

    private Connection conn;

    @BeforeEach
    void open() throws Exception {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        SchemaMigration.migrate(conn);
        try (Statement st = conn.createStatement()) {
            st.execute("insert into server(id, name, ip, port) values (1, 'a', 'a', '6697'), (2, 'b', 'b', '6697')");
            st.execute("insert into user(id, nickname, password) values (1, 'kot', 'old-secret'), (2, 'pies', null)");
        }
    }

    @AfterEach
    void close() throws Exception {
        conn.close();
    }

    private String column(int id) throws Exception {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("select password from user where id = " + id)) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    void keyringStoreUsesOneEntryPerServer() {
        InMemorySecretBackend backend = new InMemorySecretBackend();
        KeyringPasswordStore store = new KeyringPasswordStore(backend);
        store.setPassword(7, "pw");
        assertEquals("pw", backend.entries.get("server:7"));
        assertEquals(Optional.of("pw"), store.getPassword(7));
        store.setPassword(7, "");
        assertFalse(store.getPassword(7).isPresent());
        store.setPassword(7, "pw");
        store.deletePassword(7);
        assertTrue(backend.entries.isEmpty());
        assertTrue(store.isPersistent());
    }

    @Test
    void keyringFailuresAreHandled() {
        InMemorySecretBackend backend = new InMemorySecretBackend();
        KeyringPasswordStore store = new KeyringPasswordStore(backend);
        backend.failWrites = true;
        assertThrows(IllegalStateException.class, () -> store.setPassword(1, "pw"));
        backend.failReads = true;
        assertFalse(store.getPassword(1).isPresent());
    }

    @Test
    void plaintextPasswordsMoveToTheKeyring() throws Exception {
        InMemorySecretBackend backend = new InMemorySecretBackend();
        Passwords passwords = Passwords.create(Optional.of(backend), Optional.of(conn));

        assertTrue(passwords.keyringAvailable());
        assertEquals(1, passwords.migratedCount());
        assertEquals("old-secret", backend.entries.get("server:1"));
        assertNull(column(1), "plain-text copy removed");
        assertEquals(0, passwords.legacyPlaintextCount());
        assertFalse(passwords.shouldExplainFallback());
    }

    @Test
    void failedMigrationKeepsThePlaintextPassword() throws Exception {
        InMemorySecretBackend backend = new InMemorySecretBackend();
        backend.failWrites = true;
        Passwords passwords = Passwords.create(Optional.of(backend), Optional.of(conn));
        assertEquals(0, passwords.migratedCount());
        assertEquals("old-secret", column(1));
    }

    @Test
    void withoutKeyringNothingIsWrittenToDisk() throws Exception {
        Passwords passwords = Passwords.create(Optional.empty(), Optional.of(conn));
        PasswordStore store = passwords.store();

        assertFalse(passwords.keyringAvailable());
        assertFalse(store.isPersistent());
        assertEquals(1, passwords.legacyPlaintextCount());
        assertEquals(Optional.of("old-secret"), store.getPassword(1), "old password still usable");

        store.setPassword(2, "typed");
        assertEquals(Optional.of("typed"), store.getPassword(2));
        assertNull(column(2), "session password never reaches the database");

        store.setPassword(1, "new");
        assertNull(column(1), "replaced plain-text password removed");
        assertEquals(Optional.of("new"), store.getPassword(1));

        assertTrue(passwords.shouldExplainFallback());
        assertFalse(passwords.shouldExplainFallback(), "explained only once");
    }

    @Test
    void userCanDeleteLeftoverPlaintextPasswords() throws Exception {
        Passwords passwords = Passwords.create(Optional.empty(), Optional.of(conn));
        passwords.deleteLegacyPlaintext();
        assertEquals(0, passwords.legacyPlaintextCount());
        assertNull(column(1));
    }
}
