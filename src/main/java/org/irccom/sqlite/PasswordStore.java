package org.irccom.sqlite;

import java.util.Optional;

/**
 * Access to saved IRC passwords, keyed by server id. All password reads and writes go
 * through this interface so the storage backend can be replaced without touching the
 * rest of the code. The current implementation is {@link SqlitePasswordStore}
 * (plain text in config.db).
 */
public interface PasswordStore {

    Optional<String> getPassword(int serverId);

    /** Stores the password; null or empty removes it. */
    void setPassword(int serverId, String password);

    void deletePassword(int serverId);

    static PasswordStore defaultStore() {
        return new SqlitePasswordStore();
    }
}
