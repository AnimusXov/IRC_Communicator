package org.irccom.passwords;

import com.github.javakeyring.BackendNotSupportedException;
import com.github.javakeyring.Keyring;
import com.github.javakeyring.PasswordAccessException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Optional;

/**
 * OS keyring through the java-keyring library: Windows Credential Manager, macOS
 * Keychain, or the Secret Service API (GNOME Keyring / KWallet) on Linux. Entries use
 * the service name {@value #SERVICE}.
 */
public class JavaKeyringBackend implements SecretBackend {

    private static final Logger logger = LogManager.getLogger(JavaKeyringBackend.class);

    public static final String SERVICE = "IRC_Communicator";
    private static final String PROBE_ACCOUNT = "availability-check";

    private final Keyring keyring;

    private JavaKeyringBackend(Keyring keyring) {
        this.keyring = keyring;
    }

    /** Opens the keyring, or returns empty when this system has none that works. */
    public static Optional<SecretBackend> open() {
        try {
            Keyring keyring = Keyring.create();
            // a lookup of a missing entry only fails with PasswordAccessException; anything
            // else (no D-Bus session, missing native library, ...) means the keyring is unusable
            try {
                keyring.getPassword(SERVICE, PROBE_ACCOUNT);
            } catch (PasswordAccessException expected) {
                // fine: the entry doesn't exist
            }
            logger.info("Using the system keyring ({}) for saved passwords", keyring.getKeyringStorageType());
            return Optional.of(new JavaKeyringBackend(keyring));
        } catch (BackendNotSupportedException | RuntimeException | LinkageError e) {
            logger.warn("No system keyring available, passwords won't be saved: {}", e.toString());
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> read(String account) {
        try {
            String secret = keyring.getPassword(SERVICE, account);
            return secret == null || secret.isEmpty() ? Optional.empty() : Optional.of(secret);
        } catch (PasswordAccessException e) {
            // java-keyring reports a missing entry this way too
            logger.debug("No keyring entry for {}", account);
            return Optional.empty();
        } catch (RuntimeException | LinkageError e) {
            throw new SecretBackendException("Keyring read failed", e);
        }
    }

    @Override
    public void write(String account, String secret) {
        try {
            keyring.setPassword(SERVICE, account, secret);
        } catch (PasswordAccessException | RuntimeException | LinkageError e) {
            throw new SecretBackendException("Keyring write failed", e);
        }
    }

    @Override
    public void delete(String account) {
        try {
            keyring.deletePassword(SERVICE, account);
        } catch (PasswordAccessException e) {
            logger.debug("Nothing to delete for {}", account);
        } catch (RuntimeException | LinkageError e) {
            throw new SecretBackendException("Keyring delete failed", e);
        }
    }
}
