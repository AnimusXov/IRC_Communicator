package org.irccom.sqlite;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves where config.db lives.
 * <ul>
 *     <li>Windows: {@code %APPDATA%\IRC_Communicator}</li>
 *     <li>elsewhere: {@code $XDG_CONFIG_HOME/irc-communicator}, or
 *     {@code ~/.config/irc-communicator} when XDG_CONFIG_HOME is unset or not absolute</li>
 * </ul>
 * Older versions created config.db in the working directory; such a file is copied
 * once into the new folder (the old file is left in place).
 */
public final class ConfigLocation {

    private static final Logger logger = LogManager.getLogger(ConfigLocation.class);

    public static final String DATABASE_FILE = "config.db";
    static final String WINDOWS_FOLDER = "IRC_Communicator";
    static final String UNIX_FOLDER = "irc-communicator";

    private ConfigLocation() {
    }

    /** The per-user configuration folder (created if missing). */
    public static Path directory() throws IOException {
        Path dir = configDirectory(System.getProperty("os.name", ""), System.getenv(),
                Paths.get(System.getProperty("user.home")));
        createDirectory(dir);
        return dir;
    }

    /** Returns the database path, creating the folder and migrating a legacy file if needed. */
    public static Path databasePath() throws IOException {
        Path dir = directory();
        Path database = dir.resolve(DATABASE_FILE);
        Path legacy = Paths.get(DATABASE_FILE).toAbsolutePath();
        if (migrateLegacy(legacy, database)) {
            logger.info("Copied legacy {} to {} (the old file was left in place)", legacy, database);
        }
        return database;
    }

    static Path configDirectory(String osName, Map<String, String> env, Path userHome) {
        if (osName.toLowerCase(Locale.ROOT).startsWith("windows")) {
            String appData = env.get("APPDATA");
            Path base = isBlank(appData) ? userHome.resolve("AppData").resolve("Roaming") : Paths.get(appData);
            return base.resolve(WINDOWS_FOLDER);
        }
        String xdg = env.get("XDG_CONFIG_HOME");
        // the XDG spec says relative paths must be ignored
        Path base = !isBlank(xdg) && Paths.get(xdg).isAbsolute() ? Paths.get(xdg) : userHome.resolve(".config");
        return base.resolve(UNIX_FOLDER);
    }

    /**
     * Copies {@code legacy} to {@code target} when the legacy file exists and the target
     * does not. Returns true if a copy was made.
     */
    static boolean migrateLegacy(Path legacy, Path target) throws IOException {
        if (!Files.isRegularFile(legacy) || Files.exists(target)
                || legacy.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
            return false;
        }
        Files.copy(legacy, target);
        return true;
    }

    private static void createDirectory(Path dir) throws IOException {
        if (Files.isDirectory(dir)) {
            return;
        }
        Files.createDirectories(dir);
        // the database holds saved passwords: keep it private on POSIX systems
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        }
        logger.info("Created configuration folder {}", dir);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
