package org.irccom.connection;

import org.irccom.irc.model.Message;

import java.util.List;
import java.util.function.Consumer;

/**
 * Where conversations are written to disk, and where earlier lines are read back from.
 * {@link #NONE} logs nothing.
 */
public interface ConversationLog {

    ConversationLog NONE = new ConversationLog() {
        @Override
        public void log(String serverName, ConversationKey key, Message message) {
        }

        @Override
        public void loadScrollback(String serverName, ConversationKey key, Consumer<List<String>> callback) {
        }

        @Override
        public void flush() {
        }
    };

    void log(String serverName, ConversationKey key, Message message);

    /** Reads recent lines of the conversation's log; the callback may run on another thread. */
    void loadScrollback(String serverName, ConversationKey key, Consumer<List<String>> callback);

    void flush();
}
