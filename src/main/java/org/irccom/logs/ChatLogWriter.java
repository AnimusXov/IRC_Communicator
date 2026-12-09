package org.irccom.logs;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Appends lines to log files on a single background thread, so neither the FX thread
 * nor IRC threads wait for the disk. Files stay open (up to {@value #MAX_OPEN}) and are
 * flushed every {@value #FLUSH_SECONDS} seconds, on {@link #flush()} and on
 * {@link #close()}. IO errors are reported once and otherwise ignored.
 */
public class ChatLogWriter {

    private static final Logger logger = LogManager.getLogger(ChatLogWriter.class);
    static final int MAX_OPEN = 32;
    static final int FLUSH_SECONDS = 2;

    private final ScheduledExecutorService executor;
    private final AtomicBoolean warned = new AtomicBoolean();
    private final Map<Path, BufferedWriter> open = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, BufferedWriter> eldest) {
            if (size() > MAX_OPEN) {
                closeQuietly(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    public ChatLogWriter() {
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "chat-log-writer");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::flushNow, FLUSH_SECONDS, FLUSH_SECONDS, TimeUnit.SECONDS);
    }

    public void append(Path file, String line) {
        submit(() -> {
            try {
                BufferedWriter writer = open.get(file);
                if (writer == null) {
                    Files.createDirectories(file.getParent());
                    writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                    open.put(file, writer);
                }
                writer.write(line);
                writer.newLine();
            } catch (IOException e) {
                warnOnce(e);
            }
        });
    }

    /**
     * Reads the last {@code limit} lines of the given files (in order, missing files are
     * skipped) on the writer thread, after pending writes; the callback runs there too.
     */
    public void readTail(List<Path> files, int limit, Consumer<List<String>> callback) {
        submit(() -> {
            flushNow();
            List<String> lines = new ArrayList<>();
            for (Path file : files) {
                try {
                    if (Files.isRegularFile(file)) {
                        lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
                    }
                } catch (IOException e) {
                    warnOnce(e);
                }
            }
            List<String> tail = lines.size() > limit ? lines.subList(lines.size() - limit, lines.size()) : lines;
            callback.accept(Collections.unmodifiableList(new ArrayList<>(tail)));
        });
    }

    /** Flushes pending lines (returns once they are written). */
    public void flush() {
        try {
            executor.submit(this::flushNow).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.debug("Log flush interrupted: {}", e.toString());
        }
    }

    /** Writes everything and closes the files; further lines are ignored. */
    public void close() {
        if (executor.isShutdown()) {
            return;
        }
        try {
            executor.submit(() -> {
                open.values().forEach(ChatLogWriter::closeQuietly);
                open.clear();
            }).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.debug("Log close interrupted: {}", e.toString());
        }
        executor.shutdown();
    }

    private void submit(Runnable task) {
        if (!executor.isShutdown()) {
            try {
                executor.execute(task);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // closing
            }
        }
    }

    private void flushNow() {
        for (BufferedWriter writer : open.values()) {
            try {
                writer.flush();
            } catch (IOException e) {
                warnOnce(e);
            }
        }
    }

    private void warnOnce(IOException e) {
        if (warned.compareAndSet(false, true)) {
            logger.warn("Could not write chat logs (further errors are not reported): {}", e.toString());
        }
    }

    private static void closeQuietly(BufferedWriter writer) {
        try {
            writer.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }
}
