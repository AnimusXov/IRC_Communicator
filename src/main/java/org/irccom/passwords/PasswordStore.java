package org.irccom.passwords;

import java.util.Optional;

/**
 * Access to saved IRC passwords, keyed by server id. All password reads and writes go
 * through this interface; {@link Passwords} picks the implementation (the OS keyring,
 * or a session-only store when no keyring is available).
 */
public interface PasswordStore {

    Optional<String> getPassword(int serverId);

    /** Stores the password; null or empty removes it. */
    void setPassword(int serverId, String password);

    void deletePassword(int serverId);

    /** False when passwords are only kept in memory until the application closes. */
    boolean isPersistent();
}
