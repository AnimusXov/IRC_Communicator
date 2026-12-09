package org.irccom.passwords;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.sqlite.JdbcConnection;

import java.sql.Connection;
import java.util.Map;
import java.util.Optional;

/**
 * Chooses the password store and moves passwords out of the database.
 * <ul>
 *     <li>Keyring available: {@link KeyringPasswordStore}. Passwords still in the old
 *     plain-text column are copied into the keyring, checked, and then removed from
 *     the database.</li>
 *     <li>No keyring: {@link SessionPasswordStore} (memory only). Old plain-text
 *     passwords stay where they are until the user agrees to delete them.</li>
 * </ul>
 */
public final class Passwords {

    private static final Logger logger = LogManager.getLogger(Passwords.class);
    private static Passwords instance;

    private final PasswordStore store;
    private final LegacyPasswordColumn legacy;
    private final boolean keyring;
    private final int migrated;
    private boolean fallbackExplained;

    private Passwords(PasswordStore store, LegacyPasswordColumn legacy, boolean keyring, int migrated) {
        this.store = store;
        this.legacy = legacy;
        this.keyring = keyring;
        this.migrated = migrated;
    }

    /** The application-wide instance (system keyring + config.db). */
    public static synchronized Passwords get() {
        if (instance == null) {
            instance = create(JavaKeyringBackend.open(), JdbcConnection.getConnection());
        }
        return instance;
    }

    public static Passwords create(Optional<SecretBackend> backend, Optional<Connection> connection) {
        LegacyPasswordColumn legacy = new LegacyPasswordColumn(connection);
        if (backend.isPresent()) {
            KeyringPasswordStore store = new KeyringPasswordStore(backend.get());
            return new Passwords(store, legacy, true, moveToKeyring(legacy, store));
        }
        int remaining = legacy.count();
        if (remaining > 0) {
            logger.warn("No system keyring: {} old password(s) are still stored in plain text in config.db", remaining);
        }
        return new Passwords(new SessionPasswordStore(legacy), legacy, false, 0);
    }

    /** Copies plain-text passwords into the keyring and clears each one that was stored. */
    static int moveToKeyring(LegacyPasswordColumn legacy, PasswordStore keyring) {
        int moved = 0;
        for (Map.Entry<Integer, String> entry : legacy.readAll().entrySet()) {
            int serverId = entry.getKey();
            try {
                keyring.setPassword(serverId, entry.getValue());
                if (keyring.getPassword(serverId).map(entry.getValue()::equals).orElse(false)) {
                    legacy.clear(serverId);
                    moved++;
                } else {
                    logger.warn("Password of server {} could not be verified in the keyring; kept in the database", serverId);
                }
            } catch (RuntimeException e) {
                logger.warn("Password of server {} could not be moved to the keyring; kept in the database", serverId);
            }
        }
        if (moved > 0) {
            logger.info("Moved {} password(s) from config.db to the system keyring", moved);
        }
        return moved;
    }

    public PasswordStore store() {
        return store;
    }

    public boolean keyringAvailable() {
        return keyring;
    }

    /** Passwords moved from the database into the keyring at startup. */
    public int migratedCount() {
        return migrated;
    }

    /** Old passwords still stored in plain text (only possible without a keyring). */
    public int legacyPlaintextCount() {
        return keyring ? 0 : legacy.count();
    }

    public void deleteLegacyPlaintext() {
        legacy.clearAll();
    }

    /** True once per session when the user should be told why passwords aren't saved. */
    public synchronized boolean shouldExplainFallback() {
        if (keyring || fallbackExplained) {
            return false;
        }
        fallbackExplained = true;
        return true;
    }

    /** Polish hint shown in the password field when a password is stored. */
    public String storedHint() {
        return keyring ? "(zapisane w systemowym magazynie haseł)" : "(zapamiętane do zamknięcia programu)";
    }
}
