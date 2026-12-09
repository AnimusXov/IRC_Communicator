package org.irccom.connection;

import org.irccom.chat.IgnoreList;
import org.irccom.irc.model.Message;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerConnectionTest {

    private static ServerConnection connection(ConversationLog log) {
        User user = new User();
        user.setNickname("kot");
        return new ServerConnection(new Server(1, "net", "irc.example", "6697", true), user, Runnable::run, log, new IgnoreList());
    }

    private static Message msg(String nick, String text) {
        return Message.of(Message.Kind.MESSAGE, nick, text, "12:00:00");
    }

    @Test
    void conversationsAreListedServerChannelsThenQueries() {
        ServerConnection connection = connection(ConversationLog.NONE);
        connection.post(ConversationKey.query("bob"), msg("bob", "hi"));
        connection.channelJoined("#b");
        connection.channelJoined("#a");
        assertEquals("[Serwer, #b, #a, bob]", connection.conversations().toString());

        connection.channelLeft("#b", "left");
        assertEquals("[Serwer, #a, bob]", connection.conversations().toString());
        assertEquals(List.of("#a"), connection.joinedChannels());
    }

    @Test
    void messagesToUnjoinedChannelsAreDropped() {
        ServerConnection connection = connection(ConversationLog.NONE);
        connection.channelMessage("#nope", msg("bob", "x"));
        assertNull(connection.buffer(ConversationKey.channel("#nope")));
    }

    @Test
    void unreadCountsAndMentionsUntilShown() {
        ServerConnection connection = connection(ConversationLog.NONE);
        connection.channelJoined("#a");
        connection.channelMessage("#a", msg("bob", "hello"));
        connection.channelMessage("#a", msg("bob", "kot: ping"));
        String id = ConversationKey.channel("#a").id();
        assertEquals(2, connection.unread().unread(id));
        assertTrue(connection.unread().mentioned(id));
        assertEquals(2, connection.totalUnread());
        connection.markRead(ConversationKey.channel("#a"));
        assertEquals(0, connection.totalUnread());

        ConversationKey shown = ConversationKey.channel("#a");
        connection.setView(new ConnectionView() {
            @Override
            public boolean isDisplayed(ServerConnection c, ConversationKey key) {
                return key.equals(shown);
            }
        });
        connection.channelMessage("#a", msg("bob", "on screen"));
        assertEquals(0, connection.totalUnread());
    }

    @Test
    void queryFollowsNickChange() {
        ServerConnection connection = connection(ConversationLog.NONE);
        connection.post(ConversationKey.query("bob"), msg("bob", "hi"));
        connection.nickChanged("bob", "robert");
        assertNull(connection.buffer(ConversationKey.query("bob")));
        assertEquals(2, connection.buffer(ConversationKey.query("Robert")).size());
    }

    @Test
    void scrollbackIsInsertedBeforeLiveLinesAndNotLoggedAgain() {
        List<String> logged = new ArrayList<>();
        ConversationLog log = new ConversationLog() {
            @Override
            public void log(String serverName, ConversationKey key, Message message) {
                logged.add(key.id() + " " + message.getMessage());
            }

            @Override
            public void loadScrollback(String serverName, ConversationKey key, Consumer<List<String>> callback) {
                if (key.isChannel()) {
                    callback.accept(List.of("[11:00:00] <bob> earlier"));
                }
            }

            @Override
            public void flush() {
            }
        };
        ServerConnection connection = connection(log);
        connection.channelJoined("#a");
        List<Message> buffer = connection.buffer(ConversationKey.channel("#a"));
        assertEquals("[11:00:00] <bob> earlier", buffer.get(0).getMessage());
        assertTrue(buffer.get(0).isFromLog());
        assertEquals("— wcześniejsza historia —", buffer.get(1).getMessage());
        assertFalse(buffer.get(2).isFromLog());
        assertEquals(List.of("C:#a Dołączyłeś do kanału #a"), logged);
    }

    @Test
    void channelKeysAreRememberedCaseInsensitively() {
        ChannelKeys keys = new ChannelKeys();
        keys.remember("#Secret", "k1");
        assertEquals("k1", keys.get("#secret").orElseThrow());
        keys.remember("#x", "");
        assertFalse(keys.get("#x").isPresent());
        keys.forget("#SECRET");
        assertFalse(keys.get("#secret").isPresent());
    }
}
