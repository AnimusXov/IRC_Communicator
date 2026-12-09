package org.irccom.connection;

import java.util.Locale;
import java.util.Objects;

/**
 * Identifies one conversation of a connection: its server tab, a channel or a private
 * conversation. Names compare case-insensitively, as on IRC.
 */
public final class ConversationKey {

    public enum Kind { SERVER, CHANNEL, QUERY }

    private static final ConversationKey SERVER = new ConversationKey(Kind.SERVER, "");

    private final Kind kind;
    private final String name;

    private ConversationKey(Kind kind, String name) {
        this.kind = kind;
        this.name = name;
    }

    public static ConversationKey server() {
        return SERVER;
    }

    public static ConversationKey channel(String name) {
        return new ConversationKey(Kind.CHANNEL, name);
    }

    public static ConversationKey query(String nick) {
        return new ConversationKey(Kind.QUERY, nick);
    }

    public Kind getKind() {
        return kind;
    }

    /** Channel name or nick as shown; empty for the server tab. */
    public String getName() {
        return name;
    }

    public boolean isChannel() {
        return kind == Kind.CHANNEL;
    }

    public boolean isQuery() {
        return kind == Kind.QUERY;
    }

    /** Stable case-insensitive id, e.g. "C:#java". */
    public String id() {
        return kind.name().charAt(0) + ":" + name.toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ConversationKey && ((ConversationKey) o).id().equals(id());
    }

    @Override
    public int hashCode() {
        return Objects.hash(id());
    }

    /** Label in the conversation list. */
    @Override
    public String toString() {
        return kind == Kind.SERVER ? "Serwer" : name;
    }
}
