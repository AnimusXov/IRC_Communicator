package org.irccom.irc;

/**
 * Automatic reconnect with exponential backoff: 5 s, 10 s, 20 s, ... up to 5 minutes.
 * Disabled after /quit until /reconnect. Thread-safe.
 */
public class ReconnectPolicy {

    static final int BASE_DELAY_MS = 5_000;
    static final int MAX_DELAY_MS = 300_000;

    private volatile boolean enabled = true;
    private int failedAttempts;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Delay before the next attempt; each call counts as one more failed attempt. */
    public synchronized int nextDelayMillis() {
        int delay = delayFor(failedAttempts);
        failedAttempts++;
        return delay;
    }

    /** Called once a connection is fully established. */
    public synchronized void connected() {
        failedAttempts = 0;
    }

    static int delayFor(int failedAttempts) {
        long delay = (long) BASE_DELAY_MS << Math.min(failedAttempts, 16);
        return (int) Math.min(delay, MAX_DELAY_MS);
    }
}
