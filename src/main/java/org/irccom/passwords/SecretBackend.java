package org.irccom.passwords;

import java.util.Optional;

/**
 * A place to keep secrets by account name, e.g. the OS keyring. Implementations throw
 * {@link SecretBackendException} when the backend can't be used.
 */
public interface SecretBackend {

    Optional<String> read(String account);

    void write(String account, String secret);

    /** Removes the entry; a missing entry is not an error. */
    void delete(String account);
}
