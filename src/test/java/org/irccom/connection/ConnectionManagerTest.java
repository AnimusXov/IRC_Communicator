package org.irccom.connection;

import org.irccom.chat.IgnoreList;
import org.irccom.irc.model.Message;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionManagerTest {

    private final List<String> connects = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private ConnectionManager manager;

    @BeforeEach
    void setUp() {
        // the fake factory doesn't build a Kitteh client; connections work on their buffers only
        ConnectionManager.ClientFactory factory = (server, user, isUserInfo, useLogin, beforeConnect) -> {
            connects.add(server.getName());
            return null;
        };
        manager = new ConnectionManager(factory, Runnable::run, ConversationLog.NONE, id -> new IgnoreList());
        manager.addListener(new ConnectionManager.Listener() {
            @Override
            public void connectionAdded(ServerConnection connection) {
                events.add("+" + connection);
            }

            @Override
            public void connectionRemoved(ServerConnection connection) {
                events.add("-" + connection);
            }
        });
    }

    private static Server server(int id, String name) {
        return new Server(id, name, name + ".example", "6697", true);
    }

    @Test
    void sameServerIsNeverConnectedTwice() {
        ServerConnection first = manager.connect(server(1, "libera"), new User(), false, false);
        ServerConnection again = manager.connect(server(1, "libera"), new User(), false, false);
        assertSame(first, again);
        assertEquals(List.of("libera"), connects);
        assertEquals(List.of("+libera"), events);
    }

    @Test
    void eventsOnlyReachTheirConnection() {
        ServerConnection a = manager.connect(server(1, "a"), new User(), false, false);
        ServerConnection b = manager.connect(server(2, "b"), new User(), false, false);
        a.channelJoined("#java");
        a.channelMessage("#java", Message.of(Message.Kind.MESSAGE, "bob", "hello", "12:00:00"));
        b.serverLine("motd of b");

        assertEquals(2, a.buffer(ConversationKey.channel("#JAVA")).size(), "join line + message");
        assertNull(b.buffer(ConversationKey.channel("#java")));
        assertEquals(1, b.buffer(ConversationKey.server()).size());
        assertTrue(a.buffer(ConversationKey.server()).isEmpty());
        assertEquals(List.of(a, b), manager.all());
    }

    @Test
    void disconnectingOneKeepsTheOthers() {
        ServerConnection a = manager.connect(server(1, "a"), new User(), false, false);
        ServerConnection b = manager.connect(server(2, "b"), new User(), false, false);
        manager.disconnect(1, "bye");

        assertFalse(manager.find(1).isPresent());
        assertSame(b, manager.find(2).orElseThrow());
        assertTrue(a.isClosed());
        assertFalse(a.reconnectPolicy().isEnabled());
        assertTrue(events.contains("-a"));

        manager.shutdownAll("bye");
        assertTrue(manager.all().isEmpty());
        assertTrue(b.isClosed());
    }
}
