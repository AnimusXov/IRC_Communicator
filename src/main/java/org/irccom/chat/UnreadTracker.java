package org.irccom.chat;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Unread message counts and mention flags for conversations that are not on screen.
 * Keys are case-insensitive conversation names (channel or nick). Used on the FX thread.
 */
public class UnreadTracker {

    private static final class State {
        int unread;
        boolean mention;
    }

    private final Map<String, State> states = new HashMap<>();

    public void add(String conversation, boolean mention) {
        State state = states.computeIfAbsent(key(conversation), k -> new State());
        state.unread++;
        state.mention |= mention;
    }

    public void clear(String conversation) {
        states.remove(key(conversation));
    }

    public int unread(String conversation) {
        State state = states.get(key(conversation));
        return state == null ? 0 : state.unread;
    }

    public boolean mentioned(String conversation) {
        State state = states.get(key(conversation));
        return state != null && state.mention;
    }

    public void rename(String from, String to) {
        State state = states.remove(key(from));
        if (state != null) {
            states.put(key(to), state);
        }
    }

    /** Label suffix such as " (3)", or "" when nothing is unread. */
    public String badge(String conversation) {
        int count = unread(conversation);
        return count == 0 ? "" : " (" + count + ")";
    }

    private static String key(String conversation) {
        return conversation == null ? "" : conversation.toLowerCase(Locale.ROOT);
    }
}
