package org.irccom.logs;

import org.irccom.connection.ConversationKey;
import org.irccom.connection.ConversationLog;
import org.irccom.irc.model.Message;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Writes conversations to plain-text UTF-8 files (see {@link LogPaths},
 * {@link LogLineFormat}) and reads recent lines back as scrollback.
 */
public class ChatLogger implements ConversationLog {

    public static final int SCROLLBACK_LINES = 200;

    private final Path base;
    private final LogSettings settings;
    private final ChatLogWriter writer;
    private final Clock clock;

    public ChatLogger(Path base, LogSettings settings, ChatLogWriter writer, Clock clock) {
        this.base = base;
        this.settings = settings;
        this.writer = writer;
        this.clock = clock;
    }

    public Path getBase() {
        return base;
    }

    private boolean logs(ConversationKey key) {
        return settings.isEnabled() && (key.getKind() != ConversationKey.Kind.SERVER || settings.isServerTab());
    }

    @Override
    public void log(String serverName, ConversationKey key, Message message) {
        if (!logs(key)) {
            return;
        }
        String line = LogLineFormat.format(message);
        if (line != null) {
            writer.append(LogPaths.file(base, serverName, key, LocalDate.now(clock)), line);
        }
    }

    /** Last {@value #SCROLLBACK_LINES} lines of yesterday's and today's log. */
    @Override
    public void loadScrollback(String serverName, ConversationKey key, Consumer<List<String>> callback) {
        if (!logs(key)) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        writer.readTail(Arrays.asList(LogPaths.file(base, serverName, key, today.minusDays(1)),
                LogPaths.file(base, serverName, key, today)), SCROLLBACK_LINES, callback);
    }

    @Override
    public void flush() {
        writer.flush();
    }

    public void close() {
        writer.close();
    }
}
