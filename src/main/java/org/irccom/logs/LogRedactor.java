package org.irccom.logs;

import java.util.Locale;
import java.util.Set;

/**
 * Hides secrets in lines the user sends before they are shown or logged: passwords
 * for services (NickServ IDENTIFY, REGISTER, GHOST, ...) and raw PASS, AUTHENTICATE
 * and OPER lines.
 */
public final class LogRedactor {

    static final String MASK = "****";

    /** Service commands whose arguments contain a password or confirmation code. */
    private static final Set<String> SENSITIVE = Set.of("IDENTIFY", "ID", "REGISTER", "GHOST", "RECOVER", "RELEASE",
            "REGAIN", "GROUP", "SETPASS", "AUTH", "LOGIN", "DROP", "CONFIRM", "VERIFY", "RESETPASS", "SASET");

    private LogRedactor() {
    }

    /** Services are nicks ending in "Serv" (NickServ, ChanServ, ...), Q/X style bots and "nick@server" targets. */
    static boolean isService(String target) {
        String t = target.toLowerCase(Locale.ROOT);
        return t.endsWith("serv") || t.equals("q") || t.equals("x") || t.equals("ns") || t.equals("cs") || t.contains("@");
    }

    /** Text of a message or notice sent to {@code target}. */
    public static String redactOutgoing(String target, String text) {
        if (target == null || text == null || !isService(target)) {
            return text;
        }
        String[] words = text.trim().split("\\s+");
        String command = words[0].toUpperCase(Locale.ROOT);
        if (SENSITIVE.contains(command)) {
            return words[0] + (words.length > 1 ? " " + MASK : "");
        }
        if (command.equals("SET") && words.length > 1 && words[1].equalsIgnoreCase("PASSWORD")) {
            return words[0] + " " + words[1] + (words.length > 2 ? " " + MASK : "");
        }
        return text;
    }

    /** A raw protocol line (/quote, debug traffic log). */
    public static String redactRaw(String line) {
        if (line == null) {
            return null;
        }
        String trimmed = line.trim();
        String[] words = trimmed.split("\\s+", 3);
        String command = words[0].toUpperCase(Locale.ROOT);
        switch (command) {
            case "PASS":
            case "AUTHENTICATE":
                return words[0] + (words.length > 1 ? " " + MASK : "");
            case "OPER":
                return words.length > 2 ? words[0] + " " + words[1] + " " + MASK : trimmed;
            case "PRIVMSG":
            case "NOTICE":
                if (words.length == 3) {
                    String text = words[2].startsWith(":") ? words[2].substring(1) : words[2];
                    String redacted = redactOutgoing(words[1], text);
                    if (!redacted.equals(text)) {
                        return words[0] + " " + words[1] + " :" + redacted;
                    }
                }
                return trimmed;
            default:
                return trimmed;
        }
    }
}
