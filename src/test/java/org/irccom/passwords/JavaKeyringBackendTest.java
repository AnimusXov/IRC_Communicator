package org.irccom.passwords;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Round trip against the real OS keyring. Skipped when this machine has none
 * (e.g. a Linux build server without Secret Service). The test entry is deleted again.
 */
class JavaKeyringBackendTest {

    @Test
    void writesReadsAndDeletesARealEntry() {
        Optional<SecretBackend> backend = JavaKeyringBackend.open();
        assumeTrue(backend.isPresent(), "no system keyring available");
        String account = "unit-test:" + UUID.randomUUID();
        try {
            backend.get().write(account, "test-value");
            assertEquals(Optional.of("test-value"), backend.get().read(account));
        } finally {
            backend.get().delete(account);
        }
        assertFalse(backend.get().read(account).isPresent());
    }
}
