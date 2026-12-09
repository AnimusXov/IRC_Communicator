package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.controller.MainWindowController;
import org.irccom.irc.ReconnectPolicy;
import org.kitteh.irc.client.library.event.client.ClientNegotiationCompleteEvent;
import org.kitteh.irc.client.library.event.connection.ClientConnectionClosedEvent;
import org.kitteh.irc.client.library.event.connection.ClientConnectionEndedEvent;

/**
 * Reports lost connections and controls Kitteh's automatic reconnect. Kitteh reconnects
 * by itself after a fixed delay but does not re-join channels; this listener replaces
 * the delay with an exponential backoff ({@link ReconnectPolicy}), turns reconnecting
 * off after /quit, and re-joins the channels that were open once a reconnect succeeds.
 */
public class ConnectionListener {

    private static final Logger logger = LogManager.getLogger(ConnectionListener.class);

    private final MainWindowController controller;
    private final ReconnectPolicy policy;
    private boolean connectedBefore;

    public ConnectionListener(MainWindowController controller, ReconnectPolicy policy) {
        this.controller = controller;
        this.policy = policy;
    }

    @Handler
    public void onConnectionEnded(ClientConnectionEndedEvent event) {
        String cause = event.getCause().map(Throwable::getMessage)
                .orElseGet(() -> event instanceof ClientConnectionClosedEvent
                        ? ((ClientConnectionClosedEvent) event).getLastMessage().orElse("") : "");
        String reason = cause == null || cause.isEmpty() ? "" : " (" + cause + ")";
        if (!policy.isEnabled() || !event.canAttemptReconnect()) {
            event.setAttemptReconnect(false);
            logger.info("Disconnected{}", reason);
            controller.broadcast("Rozłączono z serwerem" + reason + ". Wpisz /reconnect, aby połączyć ponownie.");
            return;
        }
        int delay = policy.nextDelayMillis();
        event.setAttemptReconnect(true);
        event.setReconnectionDelay(delay);
        logger.warn("Connection lost{}, reconnecting in {} s", reason, delay / 1000);
        controller.broadcast("Utracono połączenie z serwerem" + reason + ". Ponowna próba za " + delay / 1000 + " s.");
    }

    @Handler
    public void onConnected(ClientNegotiationCompleteEvent event) {
        policy.connected();
        policy.setEnabled(true);
        controller.broadcast("Połączono z serwerem " + event.getServerInfo().getAddress().orElse(""));
        if (connectedBefore) {
            for (String channel : controller.joinedChannels()) {
                if (!event.getClient().getChannel(channel).isPresent()) {
                    logger.info("Re-joining {}", channel);
                    event.getClient().addChannel(channel);
                }
            }
        }
        connectedBefore = true;
    }
}
