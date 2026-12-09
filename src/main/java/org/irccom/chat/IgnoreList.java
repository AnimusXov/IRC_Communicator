package org.irccom.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nicknames whose messages, notices and actions are hidden; matching is
 * case-insensitive. With a {@link Store} the list is saved (per server); without one it
 * only lasts for the session.
 */
public class IgnoreList {

    /** Where an ignore list is persisted. */
    public interface Store {
        List<String> load(int serverId);

        void add(int serverId, String nick);

        void remove(int serverId, String nick);
    }

    private final Map<String, String> nicks = new ConcurrentHashMap<>();
    private final Store store;
    private final int serverId;

    /** Session-only list. */
    public IgnoreList() {
        this(null, 0);
    }

    public IgnoreList(Store store, int serverId) {
        this.store = store;
        this.serverId = serverId;
        if (store != null) {
            for (String nick : store.load(serverId)) {
                nicks.put(key(nick), nick);
            }
        }
    }

    /** Returns false if the nick was already ignored. */
    public boolean add(String nick) {
        boolean added = nicks.putIfAbsent(key(nick), nick) == null;
        if (added && store != null) {
            store.add(serverId, nick);
        }
        return added;
    }

    /** Returns false if the nick was not ignored. */
    public boolean remove(String nick) {
        boolean removed = nicks.remove(key(nick)) != null;
        if (removed && store != null) {
            store.remove(serverId, nick);
        }
        return removed;
    }

    public boolean contains(String nick) {
        return nick != null && nicks.containsKey(key(nick));
    }

    public List<String> list() {
        List<String> result = new ArrayList<>(nicks.values());
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    static String key(String nick) {
        return nick.trim().toLowerCase(Locale.ROOT);
    }
}
