package org.irccom.passwords;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fallback when no keyring is available: passwords are only kept in memory until the
 * application closes and are never written to disk. A password left in the old
 * plain-text column (see {@link LegacyPasswordColumn}) is still read, so it isn't
 * silently lost, but is dropped as soon as a new password is set or the old one removed.
 */
public class SessionPasswordStore implements PasswordStore {

    private final Map<Integer, String> passwords = new ConcurrentHashMap<>();
    private final LegacyPasswordColumn legacy;

    public SessionPasswordStore(LegacyPasswordColumn legacy) {
        this.legacy = legacy;
    }

    @Override
    public Optional<String> getPassword(int serverId) {
        String password = passwords.get(serverId);
        return password != null ? Optional.of(password) : legacy.read(serverId);
    }

    @Override
    public void setPassword(int serverId, String password) {
        if (password == null || password.isEmpty()) {
            deletePassword(serverId);
            return;
        }
        passwords.put(serverId, password);
        legacy.clear(serverId);
    }

    @Override
    public void deletePassword(int serverId) {
        passwords.remove(serverId);
        legacy.clear(serverId);
    }

    @Override
    public boolean isPersistent() {
        return false;
    }
}
