package org.irccom.connection;

import java.util.OptionalLong;

/**
 * Lag measurement: the client sends {@code PING :lag<millis>} and the server echoes
 * the token in its PONG. Kitteh 7.4.0 has no lag API of its own.
 */
public final class LagMeter {

    public static final String PREFIX = "lag";
    public static final int INTERVAL_SECONDS = 30;

    public enum Level { GOOD, SLOW, BAD }

    private LagMeter() {
    }

    public static String pingLine(long nowMillis) {
        return "PING :" + PREFIX + nowMillis;
    }

    /** Lag in ms from a PONG parameter such as "lag1700000000000", or empty if it isn't ours. */
    public static OptionalLong parse(String pongParameter, long nowMillis) {
        if (pongParameter == null) {
            return OptionalLong.empty();
        }
        String token = pongParameter.startsWith(":") ? pongParameter.substring(1) : pongParameter;
        if (!token.startsWith(PREFIX)) {
            return OptionalLong.empty();
        }
        try {
            long sent = Long.parseLong(token.substring(PREFIX.length()));
            long lag = nowMillis - sent;
            return lag < 0 ? OptionalLong.empty() : OptionalLong.of(lag);
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    /** Blue below 300 ms, orange below 1000 ms, red above. */
    public static Level level(long lagMillis) {
        if (lagMillis < 300) {
            return Level.GOOD;
        }
        return lagMillis < 1000 ? Level.SLOW : Level.BAD;
    }

    /** "48 ms", or "—" when unknown/disconnected (negative). */
    public static String label(long lagMillis) {
        return lagMillis < 0 ? "—" : lagMillis + " ms";
    }
}
