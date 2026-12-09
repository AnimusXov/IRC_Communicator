package org.irccom.passwords;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Fake keyring for tests; can be told to fail. */
public class InMemorySecretBackend implements SecretBackend {

    public final Map<String, String> entries = new HashMap<>();
    public boolean failWrites;
    public boolean failReads;

    @Override
    public Optional<String> read(String account) {
        if (failReads) {
            throw new SecretBackendException("read", new RuntimeException("locked"));
        }
        return Optional.ofNullable(entries.get(account));
    }

    @Override
    public void write(String account, String secret) {
        if (failWrites) {
            throw new SecretBackendException("write", new RuntimeException("denied"));
        }
        entries.put(account, secret);
    }

    @Override
    public void delete(String account) {
        entries.remove(account);
    }
}
