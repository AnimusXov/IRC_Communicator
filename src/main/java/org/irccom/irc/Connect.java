package org.irccom.irc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.irc.listener.NickFallbackListener;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.Client.Builder.Server.SecurityType;
import org.kitteh.irc.client.library.exception.KittehNagException;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Builds the Kitteh IRC client for a saved server and keeps it in {@link #client}.
 * <p>
 * The server table has no TLS flag, so the transport is chosen from the port:
 * {@value #TLS_PORT} (the standard IRC-over-TLS port) uses TLS, every other port
 * is plaintext. An empty or invalid port falls back to {@value #TLS_PORT} with TLS.
 */
public class Connect {

    private static final Logger logger = LogManager.getLogger(Connect.class);

    public static final int TLS_PORT = 6697;
    private static final String DEFAULT_REAL_NAME = "KhIRC";

    public static Client client;

    public Connect() {
    }

    /**
     * @param isUserInfo true when {@code user} comes from the database (saved real name,
     *                   password and auto-join channels are used), false when it only
     *                   holds the nickname/username typed on the start screen
     */
    public void connect(Server server, User user, boolean isUserInfo) {
        setDefaultNames(user);

        int port = parsePort(server.getPort());
        boolean secure = port == TLS_PORT;

        Client.Builder builder = Client.builder()
                .nick(user.getNickname())
                .name(user.getUsername())
                .realName(isUserInfo && !isBlank(user.getRealname()) ? user.getRealname() : DEFAULT_REAL_NAME);

        Client.Builder.Server serverBuilder = builder.server()
                .host(server.getIp())
                .port(port, secure ? SecurityType.SECURE : SecurityType.INSECURE);
        if (isUserInfo && !isBlank(user.getPassword())) {
            if (!secure) {
                logger.warn("Sending the server password over a plaintext connection to {}:{}", server.getIp(), port);
            }
            serverBuilder.password(user.getPassword());
        }

        // Raw traffic is only logged at debug level: it contains NickServ commands.
        builder.listeners()
                .input(line -> logger.debug("[I] {}", line))
                .output(line -> logger.debug("[O] {}", line))
                .exception(ex -> {
                    if (ex instanceof KittehNagException) {
                        logger.warn(ex.getMessage()); // advisory only, e.g. "connection is insecure"
                    } else {
                        logger.error("IRC client error", ex);
                    }
                });

        if (client != null) {
            client.shutdown();
        }
        logger.info("Connecting to {}:{} ({})", server.getIp(), port, secure ? "TLS" : "plaintext");
        client = builder.build();
        client.getEventManager().registerEventListener(
                new NickFallbackListener(user.getNickname(), user.getAlt_nickname()));
        client.connect();

        if (isUserInfo && !isBlank(user.getChannels())) {
            for (String channel : user.getChannels().split(",")) {
                if (!channel.trim().isEmpty()) {
                    client.addChannel(channel.trim());
                }
            }
        }
    }

    static int parsePort(String port) {
        if (port != null) {
            try {
                int value = Integer.parseInt(port.trim());
                if (value > 0 && value <= 65535) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // fall through to the default
            }
        }
        logger.warn("Invalid port '{}', using {}", port, TLS_PORT);
        return TLS_PORT;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    // Kitteh rejects empty nick/user names, so fall back to a guest identity.
    private static void setDefaultNames(User user) {
        int suffix = ThreadLocalRandom.current().nextInt(1000, 10000);
        if (isBlank(user.getNickname())) {
            user.setNickname("Guest" + suffix);
        }
        if (isBlank(user.getUsername())) {
            user.setUsername("Guest" + suffix);
        }
    }
}
