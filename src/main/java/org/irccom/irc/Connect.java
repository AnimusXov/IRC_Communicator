package org.irccom.irc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.irc.listener.NickFallbackListener;
import org.irccom.logs.LogRedactor;
import org.irccom.irc.listener.NickServIdentifyListener;
import org.irccom.sqlite.AuthMethod;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.Client.Builder.Server.SecurityType;
import org.kitteh.irc.client.library.exception.KittehNagException;
import org.kitteh.irc.client.library.feature.auth.SaslPlain;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Builds and connects the Kitteh IRC client for a saved server. Each connection gets its
 * own client (see {@code ConnectionManager}); nothing is kept here.
 * <p>
 * TLS is chosen per server ({@link Server#isSecure()}). An empty or invalid port falls
 * back to {@value #TLS_PORT} with TLS and {@value #PLAIN_PORT} without. The saved
 * password is used according to the server's {@link AuthMethod}.
 */
public class Connect {

    private static final Logger logger = LogManager.getLogger(Connect.class);

    public static final int TLS_PORT = 6697;
    public static final int PLAIN_PORT = 6667;
    private static final String DEFAULT_REAL_NAME = "KhIRC";

    public Connect() {
    }

    /**
     * @param isUserInfo true when {@code user} comes from the database (saved real name,
     *                   password and auto-join channels are used), false when it only
     *                   holds the nickname/username typed on the start screen
     * @param useLogin   whether the saved password may be used; the caller checks
     *                   {@link LoginPolicy} (and asks the user) before connecting
     */
    public Client connect(Server server, User user, boolean isUserInfo, boolean useLogin, Consumer<Client> beforeConnect) {
        setDefaultNames(user);

        boolean secure = server.isSecure();
        int port = parsePort(server.getPort(), secure);
        String password = isUserInfo && useLogin && !isBlank(user.getPassword()) ? user.getPassword() : null;
        AuthMethod method = password == null ? AuthMethod.NONE : user.getAuthMethod();
        if (method == AuthMethod.SASL_PLAIN && !secure) {
            method = AuthMethod.NONE; // SASL PLAIN is only used over TLS
        }

        Client.Builder builder = Client.builder()
                .nick(user.getNickname())
                .name(user.getUsername())
                .realName(isUserInfo && !isBlank(user.getRealname()) ? user.getRealname() : DEFAULT_REAL_NAME);

        Client.Builder.Server serverBuilder = builder.server()
                .host(server.getIp())
                .port(port, secure ? SecurityType.SECURE : SecurityType.INSECURE);
        if (method == AuthMethod.SERVER_PASSWORD) {
            serverBuilder.password(password);
        }
        if (method != AuthMethod.NONE && !secure) {
            logger.warn("Sending the saved password over a plaintext connection to {}:{}", server.getIp(), port);
        }

        // Raw traffic is only logged at debug level: it contains NickServ commands.
        builder.listeners()
                .input(line -> logger.debug("[I] {}", line))
                .output(line -> logger.debug("[O] {}", LogRedactor.redactRaw(line)))
                .exception(ex -> {
                    if (ex instanceof KittehNagException) {
                        logger.warn(ex.getMessage()); // advisory only, e.g. "connection is insecure"
                    } else {
                        logger.error("IRC client error", ex);
                    }
                });

        logger.info("Connecting to {}:{} ({})", server.getIp(), port, secure ? "TLS" : "plaintext");
        Client client = builder.build();
        beforeConnect.accept(client); // event handlers must be registered before the first event
        client.getEventManager().registerEventListener(
                new NickFallbackListener(user.getNickname(), user.getAlt_nickname()));
        if (method == AuthMethod.SASL_PLAIN) {
            client.getAuthManager().addProtocol(new SaslPlain(client, user.getNickname(), password));
        } else if (method == AuthMethod.NICKSERV) {
            client.getEventManager().registerEventListener(new NickServIdentifyListener(password));
        }
        logger.info("Login method: {}", method);
        client.connect();

        if (isUserInfo && !isBlank(user.getChannels())) {
            for (String channel : user.getChannels().split(",")) {
                if (!channel.trim().isEmpty()) {
                    client.addChannel(channel.trim());
                }
            }
        }
        return client;
    }

    static int parsePort(String port, boolean secure) {
        int fallback = secure ? TLS_PORT : PLAIN_PORT;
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
        logger.warn("Invalid port '{}', using {}", port, fallback);
        return fallback;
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
