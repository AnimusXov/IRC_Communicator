package org.irccom.irc;

import org.irccom.chat.IgnoreList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserCommandTest {

    /** Records IRC calls as strings and local output in lists. */
    static class FakeContext implements CommandContext, IrcActions {
        final List<String> calls = new ArrayList<>();
        final List<String> echoed = new ArrayList<>();
        final List<String> opened = new ArrayList<>();
        final IgnoreList ignore = new IgnoreList();
        String channel;
        String query;
        String topic;

        @Override public IrcActions irc() { return this; }
        @Override public Optional<String> currentChannel() { return Optional.ofNullable(channel); }
        @Override public Optional<String> currentQuery() { return Optional.ofNullable(query); }
        @Override public String ownNick() { return "me"; }
        @Override public Optional<String> topic(String c) { return Optional.ofNullable(topic); }
        @Override public void echo(String text) { echoed.add(text); }
        @Override public void echoMessage(String target, String text) { echoed.add("msg " + target + " " + text); }
        @Override public void echoAction(String target, String text) { echoed.add("action " + target + " " + text); }
        @Override public void openQuery(String nick) { opened.add(nick); }
        @Override public IgnoreList ignoreList() { return ignore; }

        @Override public void join(String c, String key) { calls.add("join " + c + (key == null ? "" : " key=" + key)); }
        @Override public void part(String c, String reason) { calls.add("part " + c + "|" + reason); }
        @Override public void sendMessage(String t, String text) { calls.add("privmsg " + t + "|" + text); }
        @Override public void sendNotice(String t, String text) { calls.add("notice " + t + "|" + text); }
        @Override public void sendAction(String t, String text) { calls.add("action " + t + "|" + text); }
        @Override public void setNick(String nick) { calls.add("nick " + nick); }
        @Override public void quit(String reason) { calls.add("quit " + reason); }
        @Override public void reconnect() { calls.add("reconnect"); }
        @Override public void setTopic(String c, String t) { calls.add("topic " + c + "|" + t); }
        @Override public void requestTopic(String c) { calls.add("topic? " + c); }
        @Override public void whois(String nick) { calls.add("whois " + nick); }
        @Override public void kick(String c, String nick, String reason) { calls.add("kick " + c + " " + nick + "|" + reason); }
        @Override public void ban(String c, String nick) { calls.add("ban " + c + " " + nick); }
        @Override public void setAway(String message) { calls.add("away " + message); }
        @Override public void back() { calls.add("back"); }
        @Override public void sendRaw(String line) { calls.add("raw " + line); }

        String lastCall() { return calls.isEmpty() ? null : calls.get(calls.size() - 1); }
        String lastEcho() { return echoed.isEmpty() ? null : echoed.get(echoed.size() - 1); }
    }

    private FakeContext ctx;

    @BeforeEach
    void setUp() {
        ctx = new FakeContext();
    }

    private void run(String line) {
        UserCommand.run(line, ctx);
    }

    @Test
    void lookupIsCaseInsensitiveAndKnowsAliases() {
        assertEquals(UserCommand.JOIN, UserCommand.fromInput("/JOIN #java").orElseThrow());
        assertEquals(UserCommand.QUOTE, UserCommand.fromInput("/raw PING x").orElseThrow());
        assertFalse(UserCommand.fromInput("/").isPresent());
        assertFalse(UserCommand.fromInput("hello").isPresent());
        assertEquals("#java", UserCommand.argumentOf("/join #java"));
    }

    @Test
    void unknownCommandIsReported() {
        run("/frobnicate x");
        assertTrue(ctx.lastEcho().startsWith("Nieznana komenda: /frobnicate"));
        assertTrue(ctx.calls.isEmpty());
    }

    @Test
    void join() {
        run("/join java");
        assertEquals("join #java", ctx.lastCall());
        run("/join #secret hunter2");
        assertEquals("join #secret key=hunter2", ctx.lastCall());
        run("/join");
        assertTrue(ctx.lastEcho().startsWith("Użycie: /join"));
    }

    @Test
    void part() {
        ctx.channel = "#cur";
        run("/part");
        assertEquals("part #cur|", ctx.lastCall());
        run("/part #other bye all");
        assertEquals("part #other|bye all", ctx.lastCall());
        run("/part see you");
        assertEquals("part #cur|see you", ctx.lastCall());
        ctx.channel = null;
        run("/part");
        assertTrue(ctx.lastEcho().startsWith("Brak kanału"));
    }

    @Test
    void msgSendsAndEchoes() {
        run("/msg bob hi there");
        assertEquals("privmsg bob|hi there", ctx.lastCall());
        assertEquals("msg bob hi there", ctx.lastEcho());
        run("/msg bob");
        assertTrue(ctx.lastEcho().startsWith("Użycie: /msg"));
    }

    @Test
    void queryOpensTabAndOptionallySends() {
        run("/query bob");
        assertEquals(List.of("bob"), ctx.opened);
        assertTrue(ctx.calls.isEmpty());
        run("/query bob hello");
        assertEquals("privmsg bob|hello", ctx.lastCall());
    }

    @Test
    void meNeedsAConversation() {
        run("/me waves");
        assertTrue(ctx.lastEcho().startsWith("/me działa"));
        ctx.query = "bob";
        run("/me waves");
        assertEquals("action bob|waves", ctx.lastCall());
        assertEquals("action bob waves", ctx.lastEcho());
    }

    @Test
    void noticeAndNick() {
        run("/notice #c hello");
        assertEquals("notice #c|hello", ctx.lastCall());
        run("/nick newme");
        assertEquals("nick newme", ctx.lastCall());
        run("/nick two words");
        assertTrue(ctx.lastEcho().startsWith("Użycie: /nick"));
    }

    @Test
    void topicShowsOrSets() {
        ctx.channel = "#c";
        ctx.topic = "old topic";
        run("/topic");
        assertEquals("Temat #c: old topic", ctx.lastEcho());
        ctx.topic = null;
        run("/topic");
        assertEquals("topic? #c", ctx.lastCall());
        run("/topic new topic");
        assertEquals("topic #c|new topic", ctx.lastCall());
        run("/topic #x other");
        assertEquals("topic #x|other", ctx.lastCall());
    }

    @Test
    void whoisKickBan() {
        run("/whois bob");
        assertEquals("whois bob", ctx.lastCall());
        run("/kick bob");
        assertEquals("Ta komenda działa tylko na kanale", ctx.lastEcho());
        ctx.channel = "#c";
        run("/kick bob go away");
        assertEquals("kick #c bob|go away", ctx.lastCall());
        run("/ban bob");
        assertEquals("ban #c bob", ctx.lastCall());
    }

    @Test
    void modeInviteListQuote() {
        run("/mode #c +m");
        assertEquals("raw MODE #c +m", ctx.lastCall());
        run("/mode #c");
        assertEquals("raw MODE #c", ctx.lastCall());
        ctx.channel = "#c";
        run("/invite bob");
        assertEquals("raw INVITE bob #c", ctx.lastCall());
        run("/invite bob #other");
        assertEquals("raw INVITE bob #other", ctx.lastCall());
        run("/list");
        assertEquals("raw LIST", ctx.lastCall());
        run("/quote PRIVMSG x :y");
        assertEquals("raw PRIVMSG x :y", ctx.lastCall());
        run("/raw VERSION");
        assertEquals("raw VERSION", ctx.lastCall());
        run("/quote PASS secret");
        assertEquals("raw PASS secret", ctx.lastCall());
        assertEquals("-> PASS ****", ctx.lastEcho(), "the echoed line never shows the password");
        run("/notice NickServ IDENTIFY secret");
        assertEquals("-> -NickServ- IDENTIFY ****", ctx.lastEcho());
    }

    @Test
    void lineBreaksAreRejected() {
        run("/quote PRIVMSG x :y\r\nQUIT");
        assertEquals("Komenda nie może zawierać znaków nowej linii", ctx.lastEcho());
        assertTrue(ctx.calls.isEmpty());
    }

    @Test
    void awayAndBack() {
        run("/away lunch");
        assertEquals("away lunch", ctx.lastCall());
        run("/away");
        assertEquals("back", ctx.lastCall());
    }

    @Test
    void ignoreAndUnignore() {
        run("/ignore");
        assertEquals("Nikogo nie ignorujesz", ctx.lastEcho());
        run("/ignore Troll");
        assertTrue(ctx.ignore.contains("troll"));
        run("/ignore");
        assertEquals("Ignorowani: Troll", ctx.lastEcho());
        run("/unignore troll");
        assertFalse(ctx.ignore.contains("Troll"));
    }

    @Test
    void quitReconnectHelp() {
        run("/quit");
        assertEquals("quit Do zobaczenia", ctx.lastCall());
        run("/quit bye");
        assertEquals("quit bye", ctx.lastCall());
        run("/reconnect");
        assertEquals("reconnect", ctx.lastCall());
        run("/help");
        assertTrue(ctx.echoed.stream().anyMatch(line -> line.contains("/msg")));
        assertTrue(ctx.echoed.stream().anyMatch(line -> line.contains("/quote") && line.contains("/raw")));
    }

    @Test
    void failingActionIsReported() {
        IrcActions failing = new FakeContext() {
            @Override public void whois(String nick) { throw new IllegalArgumentException("Brak połączenia z serwerem"); }
        };
        FakeContext wrapper = new FakeContext() {
            @Override public IrcActions irc() { return failing; }
        };
        UserCommand.run("/whois bob", wrapper);
        assertEquals("Brak połączenia z serwerem", wrapper.lastEcho());
    }
}
