package org.irccom.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLocationTest {

    private final Path home = Paths.get("home", "user").toAbsolutePath();

    @Test
    void windowsUsesAppData() {
        Path appData = home.resolve("AppData").resolve("Roaming").resolve("x");
        Map<String, String> env = Map.of("APPDATA", appData.toString());
        assertEquals(appData.resolve("IRC_Communicator"),
                ConfigLocation.configDirectory("Windows 11", env, home));
    }

    @Test
    void windowsWithoutAppDataFallsBackToHome() {
        assertEquals(home.resolve("AppData").resolve("Roaming").resolve("IRC_Communicator"),
                ConfigLocation.configDirectory("Windows 10", Map.of(), home));
    }

    @Test
    void unixUsesXdgConfigHomeWhenAbsolute() {
        Path xdg = home.resolve("xdg");
        Map<String, String> env = Map.of("XDG_CONFIG_HOME", xdg.toString());
        assertEquals(xdg.resolve("irc-communicator"), ConfigLocation.configDirectory("Linux", env, home));
    }

    @Test
    void unixIgnoresRelativeOrMissingXdgConfigHome() {
        Path expected = home.resolve(".config").resolve("irc-communicator");
        Map<String, String> env = new HashMap<>();
        assertEquals(expected, ConfigLocation.configDirectory("Mac OS X", env, home));
        env.put("XDG_CONFIG_HOME", "relative/dir");
        assertEquals(expected, ConfigLocation.configDirectory("Linux", env, home));
    }

    @Test
    void legacyDatabaseIsCopiedOnce(@TempDir Path tmp) throws Exception {
        Path legacy = tmp.resolve("config.db");
        Path target = Files.createDirectories(tmp.resolve("new")).resolve("config.db");
        Files.write(legacy, "old".getBytes(StandardCharsets.UTF_8));

        assertTrue(ConfigLocation.migrateLegacy(legacy, target));
        assertEquals("old", new String(Files.readAllBytes(target), StandardCharsets.UTF_8));
        assertTrue(Files.exists(legacy), "legacy file must be kept");

        Files.write(legacy, "newer".getBytes(StandardCharsets.UTF_8));
        assertFalse(ConfigLocation.migrateLegacy(legacy, target), "existing target is never overwritten");
        assertEquals("old", new String(Files.readAllBytes(target), StandardCharsets.UTF_8));
    }

    @Test
    void nothingToMigrateWithoutLegacyFile(@TempDir Path tmp) throws Exception {
        assertFalse(ConfigLocation.migrateLegacy(tmp.resolve("config.db"), tmp.resolve("new.db")));
    }
}
