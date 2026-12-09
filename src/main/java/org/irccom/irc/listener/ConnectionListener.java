package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.connection.ServerConnection;
import org.irccom.irc.ReconnectPolicy;
import org.kitteh.irc.client.library.event.client.ClientNegotiationCompleteEvent;
import org.kitteh.irc.client.library.event.connection.ClientConnectionClosedEvent;
import org.kitteh.irc.client.library.event.connection.ClientConnectionEndedEvent;

import java.util.Optional;

/**
 * Reports lost connections and controls Kitteh's automatic reconnect for one
 * connection. Kitteh reconnects by itself after a fixed delay but does not re-join
 * channels; this listener replaces the delay with an exponential backoff
 * ({@link ReconnectPolicy}), turns reconnecting off after /quit, and re-joins the
 * channels that were open (with their remembered keys) once a reconnect succeeds.
 */
public class ConnectionListener {

    private static final Logger logger = LogManager.getLogger(ConnectionListener.class);

    private final ServerConnection connection;
    private boolean connectedBefore;

    public ConnectionListener(ServerConnection connection) {
        this.connection = connection;
    }

    @Handler
    public void onConnectionEnded(ClientConnectionEndedEvent event) {
        ReconnectPolicy policy = connection.reconnectPolicy();
        String cause = event.getCause().map(Throwable::getMessage)
                .orElseGet(() -> event instanceof ClientConnectionClosedEvent
                        ? ((ClientConnectionClosedEvent) event).getLastMessage().orElse("") : "");
        String reason = cause == null || cause.isEmpty() ? "" : " (" + cause + ")";
        if (!policy.isEnabled() || !event.canAttemptReconnect() || connection.isClosed()) {
            event.setAttemptReconnect(false);
            connection.setState(ServerConnection.State.DISCONNECTED);
            logger.info("Disconnected from {}{}", connection, reason);
            connection.broadcast("Rozłączono z serwerem" + reason + ". Wpisz /reconnect, aby połączyć ponownie.");
            return;
        }
        int delay = policy.nextDelayMillis();
        event.setAttemptReconnect(true);
        event.setReconnectionDelay(delay);
        connection.setState(ServerConnection.State.RECONNECTING);
        logger.warn("Connection to {} lost{}, reconnecting in {} s", connection, reason, delay / 1000);
        connection.broadcast("Utracono połączenie z serwerem" + reason + ". Ponowna próba za " + delay / 1000 + " s.");
    }

    @Handler
    public void onConnected(ClientNegotiationCompleteEvent event) {
        connection.reconnectPolicy().connected();
        connection.reconnectPolicy().setEnabled(true);
        connection.setState(ServerConnection.State.CONNECTED);
        connection.sendLagPing();
        connection.broadcast("Połączono z serwerem " + event.getServerInfo().getAddress().orElse(""));
        if (connectedBefore) {
            for (String channel : connection.joinedChannels()) {
                if (!event.getClient().getChannel(channel).isPresent()) {
                    Optional<String> key = connection.channelKeys().get(channel);
                    logger.info("Re-joining {}", channel);
                    if (key.isPresent()) {
                        event.getClient().addKeyProtectedChannel(channel, key.get());
                    } else {
                        event.getClient().addChannel(channel);
                    }
                }
            }
        }
        connectedBefore = true;
    }
}
