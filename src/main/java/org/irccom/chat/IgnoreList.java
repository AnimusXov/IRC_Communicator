package org.irccom.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nicknames whose messages, notices and actions are hidden. Kept for the current
 * session only; matching is case-insensitive.
 */
public class IgnoreList {

    private final Map<String, String> nicks = new ConcurrentHashMap<>();

    /** Returns false if the nick was already ignored. */
    public boolean add(String nick) {
        return nicks.putIfAbsent(key(nick), nick) == null;
    }

    /** Returns false if the nick was not ignored. */
    public boolean remove(String nick) {
        return nicks.remove(key(nick)) != null;
    }

    public boolean contains(String nick) {
        return nick != null && nicks.containsKey(key(nick));
    }

    public List<String> list() {
        List<String> result = new ArrayList<>(nicks.values());
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    private static String key(String nick) {
        return nick.trim().toLowerCase(Locale.ROOT);
    }
}
