package org.irccom.sqlite;

import org.irccom.chat.IgnoreList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IgnoreStoreTest {

    private Connection conn;

    @BeforeEach
    void open() throws Exception {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        // a database from the previous version: no ignore_list table yet
        try (Statement st = conn.createStatement()) {
            st.execute("create table server(id integer primary key, name text not null, ip text not null, port text not null)");
            st.execute("insert into server values (1, 'a', 'a', '6697'), (2, 'b', 'b', '6697')");
        }
        SchemaMigration.migrate(conn);
    }

    @AfterEach
    void close() throws Exception {
        conn.close();
    }

    @Test
    void migrationCreatesTheTable() throws Exception {
        assertTrue(SchemaMigration.columns(conn, "ignore_list").containsAll(List.of("server_id", "nick_key", "nick")));
    }

    @Test
    void ignoreListsArePersistedPerServer() {
        SqliteIgnoreStore store = new SqliteIgnoreStore(Optional.of(conn));
        IgnoreList first = new IgnoreList(store, 1);
        assertTrue(first.add("Troll"));
        assertFalse(first.add("troll"));
        new IgnoreList(store, 2).add("spammer");

        IgnoreList reloaded = new IgnoreList(store, 1);
        assertTrue(reloaded.contains("TROLL"));
        assertEquals(List.of("Troll"), reloaded.list());
        assertFalse(reloaded.contains("spammer"), "lists are per server");

        reloaded.remove("troll");
        assertTrue(new IgnoreList(store, 1).list().isEmpty());

        store.deleteServer(2);
        assertTrue(new IgnoreList(store, 2).list().isEmpty());
    }

    @Test
    void orphanedEntriesAreRemovedOnStartup() throws Exception {
        SqliteIgnoreStore store = new SqliteIgnoreStore(Optional.of(conn));
        store.add(9, "ghost");
        SchemaMigration.migrate(conn);
        assertTrue(store.load(9).isEmpty());
    }
}
