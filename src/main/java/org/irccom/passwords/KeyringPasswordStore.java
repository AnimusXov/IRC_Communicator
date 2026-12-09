package org.irccom.passwords;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Optional;

/**
 * Passwords in a {@link SecretBackend} (the OS keyring), one entry per server under the
 * account name {@code server:<id>}.
 */
public class KeyringPasswordStore implements PasswordStore {

    private static final Logger logger = LogManager.getLogger(KeyringPasswordStore.class);

    private final SecretBackend backend;

    public KeyringPasswordStore(SecretBackend backend) {
        this.backend = backend;
    }

    static String account(int serverId) {
        return "server:" + serverId;
    }

    @Override
    public Optional<String> getPassword(int serverId) {
        try {
            return backend.read(account(serverId));
        } catch (SecretBackendException e) {
            logger.warn("Could not read the saved password for server {}: {}", serverId, e.getCause().toString());
            return Optional.empty();
        }
    }

    /**
     * @throws IllegalStateException when the keyring refused to store the password
     */
    @Override
    public void setPassword(int serverId, String password) {
        if (password == null || password.isEmpty()) {
            deletePassword(serverId);
            return;
        }
        try {
            backend.write(account(serverId), password);
        } catch (SecretBackendException e) {
            logger.error("Could not store the password for server {}: {}", serverId, e.getCause().toString());
            throw new IllegalStateException("Nie udało się zapisać hasła w systemowym magazynie haseł", e);
        }
    }

    @Override
    public void deletePassword(int serverId) {
        try {
            backend.delete(account(serverId));
        } catch (SecretBackendException e) {
            logger.warn("Could not delete the saved password for server {}: {}", serverId, e.getCause().toString());
        }
    }

    @Override
    public boolean isPersistent() {
        return true;
    }
}
