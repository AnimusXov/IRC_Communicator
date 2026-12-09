package org.irccom.connection;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.chat.IgnoreList;
import org.irccom.irc.listener.ConnectionListener;
import org.irccom.irc.listener.IRCHandler;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.kitteh.irc.client.library.Client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Owns all open connections, at most one per saved server. Each connection has its own
 * Kitteh client with its own {@link IRCHandler} and {@link ConnectionListener}, so events
 * only reach that connection's buffers.
 */
public class ConnectionManager {

    private static final Logger logger = LogManager.getLogger(ConnectionManager.class);

    /** Builds and connects a client; must call {@code beforeConnect} before connecting. */
    public interface ClientFactory {
        Client connect(Server server, User user, boolean isUserInfo, boolean useLogin, Consumer<Client> beforeConnect);
    }

    /** Callbacks for the chat window (called on the thread that changed the registry). */
    public interface Listener {
        void connectionAdded(ServerConnection connection);

        void connectionRemoved(ServerConnection connection);
    }

    private final ClientFactory factory;
    private final Executor ui;
    private final ConversationLog log;
    private final IntFunction<IgnoreList> ignoreLists;
    private final Map<Integer, ServerConnection> connections = new ConcurrentHashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService lagScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "lag-meter");
        thread.setDaemon(true);
        return thread;
    });

    public ConnectionManager(ClientFactory factory, Executor ui, ConversationLog log, IntFunction<IgnoreList> ignoreLists) {
        this.factory = factory;
        this.ui = ui;
        this.log = log;
        this.ignoreLists = ignoreLists;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public Optional<ServerConnection> find(int serverId) {
        return Optional.ofNullable(connections.get(serverId));
    }

    /** Open connections in the order they were made. */
    public List<ServerConnection> all() {
        List<ServerConnection> result = new ArrayList<>(connections.values());
        result.sort((a, b) -> Long.compare(a.createdAt, b.createdAt));
        return result;
    }

    /**
     * Connects to a saved server, or returns the existing connection if there is one
     * (a server is never connected twice).
     */
    public synchronized ServerConnection connect(Server server, User user, boolean isUserInfo, boolean useLogin) {
        ServerConnection existing = connections.get(server.getId());
        if (existing != null) {
            logger.info("Already connected to {}", server.getName());
            return existing;
        }
        ServerConnection connection = new ServerConnection(server, user, ui, log, ignoreLists.apply(server.getId()));
        connections.put(server.getId(), connection);
        factory.connect(server, user, isUserInfo, useLogin, client -> {
            connection.attach(client);
            client.getEventManager().registerEventListener(new IRCHandler(connection));
            client.getEventManager().registerEventListener(new ConnectionListener(connection));
        });
        connection.startLagMeter(lagScheduler);
        listeners.forEach(listener -> listener.connectionAdded(connection));
        return connection;
    }

    /** Disconnects one server and removes its conversations. */
    public synchronized void disconnect(int serverId, String reason) {
        ServerConnection connection = connections.remove(serverId);
        if (connection != null) {
            connection.shutdown(reason);
            listeners.forEach(listener -> listener.connectionRemoved(connection));
        }
    }

    /** Disconnects everything (application exit). */
    public synchronized void shutdownAll(String reason) {
        for (ServerConnection connection : all()) {
            disconnect(connection.getId(), reason);
        }
        log.flush();
    }
}
