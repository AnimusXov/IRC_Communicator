package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.kitteh.irc.client.library.event.client.NickRejectedEvent;

/**
 * Switches to the alternative nickname when the server rejects the primary one
 * (nickname in use, erroneous nickname, ...). Kitteh's builder has no alternative-nick
 * option; it fires {@link NickRejectedEvent} and lets listeners pick the next nick.
 * If the alternative is rejected too, Kitteh's default (appending a character) is kept.
 * <p>
 * Registered in {@code Connect} before connecting, because the rejection usually
 * happens before the main window exists.
 */
public class NickFallbackListener {

    private static final Logger logger = LogManager.getLogger(NickFallbackListener.class);

    private final String primaryNick;
    private final String alternativeNick;

    public NickFallbackListener(String primaryNick, String alternativeNick) {
        this.primaryNick = primaryNick;
        this.alternativeNick = alternativeNick;
    }

    @Handler
    public void onNickRejected(NickRejectedEvent event) {
        String next = nextNick(event.getAttemptedNick(), primaryNick, alternativeNick);
        if (next != null) {
            event.setNewNick(next);
        }
        logger.warn("Nickname {} was rejected, trying {}", event.getAttemptedNick(), event.getNewNick());
    }

    /** Returns the alternative nick when the primary one was rejected, otherwise null. */
    static String nextNick(String attempted, String primary, String alternative) {
        if (alternative == null || alternative.trim().isEmpty() || attempted == null) {
            return null;
        }
        String alt = alternative.trim();
        if (attempted.equalsIgnoreCase(primary) && !alt.equalsIgnoreCase(primary)) {
            return alt;
        }
        return null;
    }
}
