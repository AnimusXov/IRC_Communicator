package org.irccom.irc;

/**
 * Small helpers for channel mode commands.
 */
public final class ChannelModes {

    private ChannelModes() {
    }

    /**
     * Ban mask for a user: {@code nick!*@host}, or {@code nick!*@*} when the host is not
     * known (e.g. the user was only seen in a NAMES reply).
     */
    public static String banMask(String nick, String host) {
        String safeHost = host == null || host.trim().isEmpty() ? "*" : host.trim();
        return nick + "!*@" + safeHost;
    }

    /** A channel key can't be empty or contain spaces/commas. */
    public static boolean isValidKey(String key) {
        return key != null && !key.isEmpty()
                && key.chars().noneMatch(c -> Character.isWhitespace(c) || c == ',');
    }
}
