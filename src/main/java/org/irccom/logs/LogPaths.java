package org.irccom.logs;

import org.irccom.connection.ConversationKey;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

/**
 * Log file locations: {@code <base>/<server>/<conversation>/YYYY-MM-DD.log}.
 * <p>
 * Names are lower-cased (IRC names are case-insensitive) and characters that Windows
 * doesn't allow in file names are percent-encoded, as is "%" itself, so different
 * names always map to different folders ({@code #c++} and {@code #c__} stay apart).
 * The server tab uses the folder {@code (server)}, which can't clash with a nick or
 * channel because IRC names can't contain parentheses.
 */
public final class LogPaths {

    static final String SERVER_FOLDER = "(server)";
    private static final String ILLEGAL = "<>:\"/\\|?*%";
    private static final Set<String> RESERVED = Set.of("con", "prn", "aux", "nul",
            "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9");

    private LogPaths() {
    }

    public static Path file(Path base, String serverName, ConversationKey key, LocalDate date) {
        return folder(base, serverName, key).resolve(date + ".log");
    }

    public static Path folder(Path base, String serverName, ConversationKey key) {
        String conversation = key.getKind() == ConversationKey.Kind.SERVER ? SERVER_FOLDER : sanitize(key.getName());
        return base.resolve(sanitize(serverName)).resolve(conversation);
    }

    /** Turns any name into a safe, distinct file name. */
    public static String sanitize(String name) {
        String lower = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            return "_";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            boolean last = i == lower.length() - 1;
            if (c < 32 || ILLEGAL.indexOf(c) >= 0 || (last && (c == '.' || c == ' '))) {
                out.append('%').append(String.format("%02X", (int) c));
            } else {
                out.append(c);
            }
        }
        String result = out.toString();
        String base = result.contains(".") ? result.substring(0, result.indexOf('.')) : result;
        if (RESERVED.contains(base)) {
            // encode the first character: an escape can only come from encoding, so this stays unique
            result = String.format("%%%02X", (int) result.charAt(0)) + result.substring(1);
        }
        return result;
    }
}
