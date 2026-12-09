package org.irccom.connection;

import org.irccom.chat.IgnoreList;
import org.irccom.irc.model.Message;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LagAndNavTest {

    @Test
    void lagTokensRoundTrip() {
        assertEquals("PING :lag1000", LagMeter.pingLine(1000));
        assertEquals(OptionalLong.of(48), LagMeter.parse("lag1000", 1048));
        assertEquals(OptionalLong.of(48), LagMeter.parse(":lag1000", 1048));
        assertFalse(LagMeter.parse("irc.example.org", 1048).isPresent(), "server PONGs are not ours");
        assertFalse(LagMeter.parse("lagX", 1048).isPresent());
        assertFalse(LagMeter.parse("lag2000", 1048).isPresent(), "negative lag is ignored");
        assertFalse(LagMeter.parse(null, 1).isPresent());
    }

    @Test
    void lagColoursAndLabel() {
        assertEquals(LagMeter.Level.GOOD, LagMeter.level(0));
        assertEquals(LagMeter.Level.GOOD, LagMeter.level(299));
        assertEquals(LagMeter.Level.SLOW, LagMeter.level(300));
        assertEquals(LagMeter.Level.SLOW, LagMeter.level(999));
        assertEquals(LagMeter.Level.BAD, LagMeter.level(1000));
        assertEquals("48 ms", LagMeter.label(48));
        assertEquals("—", LagMeter.label(-1));
    }

    @Test
    void connectionTracksStateAndLag() {
        ServerConnection connection = connection(1, "net");
        assertEquals(ServerConnection.State.CONNECTING, connection.getState());
        assertEquals(-1, connection.getLagMillis());
        connection.setState(ServerConnection.State.CONNECTED);
        assertTrue(connection.pongReceived("lag" + (System.currentTimeMillis() - 50)));
        assertTrue(connection.getLagMillis() >= 50);
        assertFalse(connection.pongReceived("irc.example.org"));
        connection.setState(ServerConnection.State.RECONNECTING);
        assertEquals(-1, connection.getLagMillis(), "lag is unknown while not connected");
    }

    private static ServerConnection connection(int id, String name) {
        User user = new User();
        user.setNickname("me");
        return new ServerConnection(new Server(id, name, name + ".example", "6697", true), user, Runnable::run,
                ConversationLog.NONE, new IgnoreList());
    }

    @Test
    void switcherListsServersWithTheirConversations() {
        ServerConnection a = connection(1, "Libera");
        ServerConnection b = connection(2, "OFTC");
        a.channelJoined("#java");
        a.post(ConversationKey.query("bob"), Message.of(Message.Kind.MESSAGE, "bob", "hi", "12:00:00"));
        b.channelJoined("#debian");

        List<NavModel.Entry> entries = NavModel.build(List.of(a, b));
        assertEquals("Libera, #java, bob, OFTC, #debian",
                entries.stream().map(NavModel.Entry::label).collect(Collectors.joining(", ")));
        assertTrue(entries.get(0).isServer());
        assertTrue(entries.get(3).isServer());

        assertEquals(3, NavModel.neighbour(entries, a, ConversationKey.query("bob"), 1));
        assertEquals(4, NavModel.neighbour(entries, a, ConversationKey.server(), -1), "wraps around");
        assertEquals(0, NavModel.neighbour(entries, b, ConversationKey.channel("#debian"), 1));
    }
}
