package org.irccom.connection;

import java.util.ArrayList;
import java.util.List;

/**
 * Order of the channel switcher (tree and bottom tabs): each server, then its channels
 * and private conversations, then the next server.
 */
public final class NavModel {

    /** One entry of the switcher. */
    public static final class Entry {
        public final ServerConnection connection;
        public final ConversationKey key;

        public Entry(ServerConnection connection, ConversationKey key) {
            this.connection = connection;
            this.key = key;
        }

        public boolean isServer() {
            return key.getKind() == ConversationKey.Kind.SERVER;
        }

        /** Label: server name for the server entry, otherwise the channel or nick. */
        public String label() {
            return isServer() ? connection.getServer().getName() : key.getName();
        }

        public boolean matches(ServerConnection connection, ConversationKey key) {
            return this.connection == connection && this.key.equals(key);
        }

        @Override
        public String toString() {
            return label();
        }
    }

    private NavModel() {
    }

    /** Flat list in display order (must be called on the UI thread). */
    public static List<Entry> build(List<ServerConnection> connections) {
        List<Entry> entries = new ArrayList<>();
        for (ServerConnection connection : connections) {
            for (ConversationKey key : connection.conversations()) {
                entries.add(new Entry(connection, key));
            }
        }
        return entries;
    }

    /** Index of the entry {@code step} positions away (wrapping), or -1 if {@code current} isn't listed. */
    public static int neighbour(List<Entry> entries, ServerConnection connection, ConversationKey key, int step) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).matches(connection, key)) {
                return Math.floorMod(i + step, entries.size());
            }
        }
        return entries.isEmpty() ? -1 : 0;
    }
}
