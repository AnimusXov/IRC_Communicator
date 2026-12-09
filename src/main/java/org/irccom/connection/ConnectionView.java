package org.irccom.connection;

import org.irccom.irc.model.Message;
import org.kitteh.irc.client.library.element.mode.ModeInfo;

import java.util.List;

/**
 * What the chat window does with changes of a connection. All calls happen on the UI
 * thread. {@link #NONE} is used until a window is attached.
 */
public interface ConnectionView {

    ConnectionView NONE = new ConnectionView() {
    };

    /** Whether the conversation is currently on screen (on-screen messages don't count as unread). */
    default boolean isDisplayed(ServerConnection connection, ConversationKey key) {
        return false;
    }

    default void messageAdded(ServerConnection connection, ConversationKey key, Message message) {
    }

    /** Conversations were added, removed or renamed, or unread counts changed. */
    default void conversationsChanged(ServerConnection connection) {
    }

    default void usersChanged(ServerConnection connection, String channel) {
    }

    default void topicChanged(ServerConnection connection, String channel, String topic) {
    }

    default void serverNameChanged(ServerConnection connection, String name) {
    }

    /** Connected / reconnecting / disconnected changed. */
    default void stateChanged(ServerConnection connection) {
        conversationsChanged(connection);
    }

    /** A new lag value was measured (or the connection dropped). */
    default void lagChanged(ServerConnection connection) {
    }

    /** A ban list requested with {@link ServerConnection#requestBanList} arrived. */
    default void showBanList(ServerConnection connection, String channel, List<ModeInfo> bans) {
    }

    /** Opens the conversation and shows it. */
    default void focus(ServerConnection connection, ConversationKey key) {
    }
}
