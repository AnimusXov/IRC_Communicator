package org.irccom.logs;

import org.irccom.connection.ConversationKey;
import org.irccom.irc.model.Message;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogsTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC);

    // ------------------------------------------------------------ paths

    @Test
    void pathsAreLowerCaseAndSafe() {
        Path base = Paths.get("logs");
        assertEquals(Paths.get("logs", "libera", "#java", "2026-12-09.log"),
                LogPaths.file(base, "Libera", ConversationKey.channel("#Java"), LocalDate.of(2026, 12, 9)));
        assertEquals(Paths.get("logs", "libera", "(server)"), LogPaths.folder(base, "libera", ConversationKey.server()));
        assertEquals("a%3Ab%2Fc%5C%7Cd%3F%2A%22%3C%3E", LogPaths.sanitize("a:b/c\\|d?*\"<>"));
        assertEquals("name%2E", LogPaths.sanitize("name."));
        assertEquals("%63on", LogPaths.sanitize("CON"));
        assertEquals("%6Eul.txt", LogPaths.sanitize("nul.txt"));
        assertEquals("_", LogPaths.sanitize(" "));
    }

    @Test
    void differentNamesNeverShareAFolder() {
        List<String> names = List.of("#c++", "#c__", "#c%2B%2B", "#c/", "#c%2F", "con", "%63on", "_con", "a.", "a%2E");
        Set<String> sanitized = new HashSet<>();
        for (String name : names) {
            assertTrue(sanitized.add(LogPaths.sanitize(name)), "collision for " + name);
        }
        assertEquals("#c++", LogPaths.sanitize("#c++"));
    }

    // ------------------------------------------------------------ line format

    @Test
    void linesLookLikeTheChatWindow() {
        assertEquals("[12:00:00] <bob> hi bold", LogLineFormat.format(Message.of(Message.Kind.MESSAGE, "bob", "hi \u0002bold\u0002", "12:00:00")));
        assertEquals("[12:00:01] * bob waves", LogLineFormat.format(Message.of(Message.Kind.ACTION, "bob", "waves", "12:00:01")));
        assertEquals("[12:00:02] -ChanServ- note", LogLineFormat.format(Message.of(Message.Kind.NOTICE, "ChanServ", "note", "12:00:02")));
        assertEquals("[12:00:03] → bob dołączył", LogLineFormat.format(Message.of(Message.Kind.EVENT, null, "→ bob dołączył", "12:00:03")));
        assertEquals("[12:00:04] a b", LogLineFormat.format(Message.of(Message.Kind.MESSAGE, null, "a\nb", "12:00:04")));
        assertNull(LogLineFormat.format(Message.fromLog("[11:00:00] <x> old")));
    }

    // ------------------------------------------------------------ redaction

    @Test
    void servicePasswordsAreMasked() {
        assertEquals("IDENTIFY ****", LogRedactor.redactOutgoing("NickServ", "IDENTIFY hunter2"));
        assertEquals("identify ****", LogRedactor.redactOutgoing("nickserv", "identify kot hunter2"));
        assertEquals("REGISTER ****", LogRedactor.redactOutgoing("NickServ", "REGISTER pw me@example.org"));
        assertEquals("GHOST ****", LogRedactor.redactOutgoing("NickServ", "GHOST kot pw"));
        assertEquals("SET PASSWORD ****", LogRedactor.redactOutgoing("NickServ", "SET PASSWORD newpw"));
        assertEquals("AUTH ****", LogRedactor.redactOutgoing("Q@CServe.quakenet.org", "AUTH user pw"));
        assertEquals("INFO kot", LogRedactor.redactOutgoing("NickServ", "INFO kot"));
        assertEquals("IDENTIFY is a word", LogRedactor.redactOutgoing("#channel", "IDENTIFY is a word"));
        assertEquals("identify me", LogRedactor.redactOutgoing("bob", "identify me"));
    }

    @Test
    void rawSecretsAreMasked() {
        assertEquals("PASS ****", LogRedactor.redactRaw("PASS secret"));
        assertEquals("AUTHENTICATE ****", LogRedactor.redactRaw("AUTHENTICATE a2F0AGthdABwdw=="));
        assertEquals("OPER admin ****", LogRedactor.redactRaw("OPER admin pw"));
        assertEquals("PRIVMSG NickServ :IDENTIFY ****", LogRedactor.redactRaw("PRIVMSG NickServ :IDENTIFY pw"));
        assertEquals("PRIVMSG #c :hello", LogRedactor.redactRaw("PRIVMSG #c :hello"));
        assertEquals("JOIN #c", LogRedactor.redactRaw("JOIN #c"));
    }

    // ------------------------------------------------------------ writer and logger

    @Test
    void writerFlushesOnCloseAndReadsTails(@TempDir Path dir) throws Exception {
        ChatLogWriter writer = new ChatLogWriter();
        Path file = dir.resolve("a").resolve("x.log");
        for (int i = 0; i < 5; i++) {
            writer.append(file, "line " + i);
        }
        List<String> tail = new ArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        writer.readTail(List.of(dir.resolve("missing.log"), file), 2, lines -> {
            tail.addAll(lines);
            done.countDown();
        });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(List.of("line 3", "line 4"), tail);
        writer.append(file, "last");
        writer.close();
        assertEquals(6, Files.readAllLines(file, StandardCharsets.UTF_8).size());
        writer.append(file, "ignored after close");
    }

    @Test
    void ioErrorsDoNotThrow(@TempDir Path dir) throws Exception {
        Path blocker = Files.writeString(dir.resolve("file"), "x");
        ChatLogWriter writer = new ChatLogWriter();
        writer.append(blocker.resolve("sub").resolve("x.log"), "cannot be written");
        writer.close();
        assertFalse(Files.exists(blocker.resolve("sub")));
    }

    @Test
    void loggerRespectsSettingsAndLoadsScrollback(@TempDir Path dir) throws Exception {
        LogSettings settings = new LogSettings(true, false);
        ChatLogger logger = new ChatLogger(dir, settings, new ChatLogWriter(), CLOCK);
        ConversationKey channel = ConversationKey.channel("#c++");
        Files.createDirectories(LogPaths.folder(dir, "net", channel));
        Files.writeString(LogPaths.file(dir, "net", channel, LocalDate.of(2026, 12, 8)), "[23:59:00] <bob> yesterday\n");

        logger.log("net", channel, Message.of(Message.Kind.MESSAGE, "bob", "today", "12:00:00"));
        logger.log("net", ConversationKey.server(), Message.of(Message.Kind.EVENT, null, "motd", "12:00:00"));
        logger.log("net", channel, Message.fromLog("[old] not again"));
        settings.setEnabled(false);
        logger.log("net", channel, Message.of(Message.Kind.MESSAGE, "bob", "not logged", "12:00:01"));
        settings.setEnabled(true);

        List<String> scrollback = new ArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        logger.loadScrollback("net", channel, lines -> {
            scrollback.addAll(lines);
            done.countDown();
        });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(List.of("[23:59:00] <bob> yesterday", "[12:00:00] <bob> today"), scrollback);
        assertFalse(Files.exists(LogPaths.folder(dir, "net", ConversationKey.server())), "server tab not logged by default");

        settings.setServerTab(true);
        logger.log("net", ConversationKey.server(), Message.of(Message.Kind.EVENT, null, "motd", "12:00:02"));
        logger.close();
        assertEquals(List.of("[12:00:02] motd"),
                Files.readAllLines(LogPaths.file(dir, "net", ConversationKey.server(), LocalDate.of(2026, 12, 9))));
    }
}
