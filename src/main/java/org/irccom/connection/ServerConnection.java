package org.irccom.connection;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.chat.Highlight;
import org.irccom.chat.IgnoreList;
import org.irccom.chat.UnreadTracker;
import org.irccom.irc.IrcActions;
import org.irccom.irc.KittehIrcActions;
import org.irccom.irc.ReconnectPolicy;
import org.irccom.irc.model.Message;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.mode.ModeInfo;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * One connection to a saved server: its Kitteh client, IRC actions, reconnect state,
 * channel keys, ignore list, and the message buffers of its conversations.
 * <p>
 * Event handlers call the {@code public} methods from IRC threads; they hand the work to
 * the UI executor, so buffers, the conversation list and unread counts are only changed
 * on the UI thread.
 */
public class ServerConnection {

    /** Connection status shown in the channel switcher. */
    public enum State { CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED }

    private static final Logger logger = LogManager.getLogger(ServerConnection.class);
    static final int BUFFER_LIMIT = 2000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Server server;
    private final User user;
    private final Executor ui;
    private final ConversationLog log;
    private volatile Client client;
    private final ReconnectPolicy reconnectPolicy = new ReconnectPolicy();
    private final ChannelKeys channelKeys = new ChannelKeys();
    private final IgnoreList ignoreList;
    private final IrcActions actions;

    private final ObservableList<ConversationKey> conversations = FXCollections.observableArrayList();
    private final Map<ConversationKey, ObservableList<Message>> buffers = new HashMap<>();
    private final UnreadTracker unread = new UnreadTracker();
    private final Set<String> joinedChannels = ConcurrentHashMap.newKeySet();
    private final Set<String> pendingBanLists = ConcurrentHashMap.newKeySet();
    private volatile ConnectionView view = ConnectionView.NONE;
    private volatile boolean closed;
    private volatile State state = State.CONNECTING;
    private volatile long lagMillis = -1;
    private volatile ScheduledFuture<?> lagTask;
    final long createdAt = System.nanoTime();

    public ServerConnection(Server server, User user, Executor ui, ConversationLog log, IgnoreList ignoreList) {
        this.server = server;
        this.user = user;
        this.ui = ui;
        this.log = log;
        this.ignoreList = ignoreList;
        this.actions = new KittehIrcActions(this::getClient, reconnectPolicy, channelKeys);
        ConversationKey serverKey = ConversationKey.server();
        conversations.add(serverKey);
        buffers.put(serverKey, FXCollections.observableArrayList());
        loadScrollback(serverKey);
    }

    // ---------------------------------------------------------------- accessors

    public int getId() {
        return server.getId();
    }

    public Server getServer() {
        return server;
    }

    public User getUser() {
        return user;
    }

    public Client getClient() {
        return client;
    }

    public void attach(Client client) {
        this.client = client;
    }

    public IrcActions actions() {
        return actions;
    }

    public ReconnectPolicy reconnectPolicy() {
        return reconnectPolicy;
    }

    public ChannelKeys channelKeys() {
        return channelKeys;
    }

    public IgnoreList ignoreList() {
        return ignoreList;
    }

    public boolean isIgnored(String nick) {
        return ignoreList.contains(nick);
    }

    public String ownNick() {
        Client current = client;
        return current == null ? user.getNickname() : current.getNick();
    }

    public void setView(ConnectionView view) {
        this.view = view == null ? ConnectionView.NONE : view;
    }

    /** Conversation list (UI thread only): the server tab, channels, then private conversations. */
    public ObservableList<ConversationKey> conversations() {
        return conversations;
    }

    /** Buffer of a conversation, or null if it isn't open (UI thread only). */
    public ObservableList<Message> buffer(ConversationKey key) {
        return buffers.get(key);
    }

    public UnreadTracker unread() {
        return unread;
    }

    /** Total unread messages of this connection, for the server tab badge (UI thread only). */
    public int totalUnread() {
        return conversations.stream().mapToInt(key -> unread.unread(key.id())).sum();
    }

    public boolean anyMention() {
        return conversations.stream().anyMatch(key -> unread.mentioned(key.id()));
    }

    /** Names of the joined channels (any thread). */
    public List<String> joinedChannels() {
        return new ArrayList<>(joinedChannels);
    }

    /** Current Kitteh state of a joined channel. */
    public Optional<Channel> channel(String name) {
        Client current = client;
        return current == null || name == null ? Optional.empty() : current.getChannel(name);
    }

    public static String now() {
        return LocalDateTime.now().format(TIME);
    }

    public static Message event(String text) {
        return Message.of(Message.Kind.EVENT, null, text, now());
    }

    // ---------------------------------------------------------------- buffer changes (UI thread)

    private void onUi(Runnable task) {
        if (!closed) {
            ui.execute(task);
        }
    }

    private ObservableList<Message> open(ConversationKey key) {
        ObservableList<Message> buffer = buffers.get(key);
        if (buffer == null) {
            buffer = FXCollections.observableArrayList();
            buffers.put(key, buffer);
            if (key.isChannel()) {
                // channels before private conversations
                int index = 1;
                while (index < conversations.size() && conversations.get(index).isChannel()) {
                    index++;
                }
                conversations.add(index, key);
            } else {
                conversations.add(key);
            }
            loadScrollback(key);
            view.conversationsChanged(this);
        }
        return buffer;
    }

    private void loadScrollback(ConversationKey key) {
        log.loadScrollback(server.getName(), key, lines -> {
            if (lines.isEmpty()) {
                return;
            }
            onUi(() -> {
                ObservableList<Message> buffer = buffers.get(key);
                if (buffer == null) {
                    return;
                }
                List<Message> history = new ArrayList<>();
                for (String line : lines) {
                    history.add(Message.fromLog(line));
                }
                history.add(Message.fromLog("— wcześniejsza historia —"));
                buffer.addAll(0, history);
            });
        });
    }

    private void append(ConversationKey key, ObservableList<Message> buffer, Message message) {
        buffer.add(message);
        if (buffer.size() > BUFFER_LIMIT) {
            buffer.remove(0, buffer.size() - BUFFER_LIMIT);
        }
        log.log(server.getName(), key, message);
        Message.Kind kind = message.getKind();
        boolean counts = kind == Message.Kind.MESSAGE || kind == Message.Kind.ACTION || kind == Message.Kind.NOTICE;
        if (counts && !view.isDisplayed(this, key)) {
            unread.add(key.id(), message.isHighlight() || key.isQuery());
            view.conversationsChanged(this);
        }
        view.messageAdded(this, key, message);
    }

    /** Adds a message, opening the server tab or private conversation if needed; channels must be joined. */
    public void post(ConversationKey key, Message message) {
        onUi(() -> addNow(key, message));
    }

    /** Same as {@link #post}, for callers already on the UI thread. */
    public void addNow(ConversationKey key, Message message) {
        ObservableList<Message> buffer = key.isChannel() ? buffers.get(key) : open(key);
        if (buffer != null) {
            append(key, buffer, message);
        }
    }

    /** Adds to the private conversation if it is open, otherwise to the server tab. */
    public void postToQueryOrServer(String nick, Message message) {
        onUi(() -> {
            ConversationKey query = ConversationKey.query(nick);
            addNow(buffers.containsKey(query) ? query : ConversationKey.server(), message);
        });
    }

    /** Adds to the private conversation only if it is open. */
    public void postToOpenQuery(String nick, Message message) {
        onUi(() -> {
            ConversationKey query = ConversationKey.query(nick);
            if (buffers.containsKey(query)) {
                addNow(query, message);
            }
        });
    }

    /** A message from someone else in a channel; highlighted when it mentions our nick. */
    public void channelMessage(String channel, Message message) {
        message.setHighlight(Highlight.mentions(message.getMessage(), ownNick()));
        post(ConversationKey.channel(channel), message);
    }

    public void serverLine(String text) {
        post(ConversationKey.server(), event(text));
    }

    public void channelEvent(String channel, String text) {
        post(ConversationKey.channel(channel), event(text));
    }

    /** A join (JOIN) or part/quit/kick (PART) line in a channel. */
    public void channelEvent(String channel, Message.Kind kind, String text) {
        post(ConversationKey.channel(channel), Message.of(kind, null, text, now()));
    }

    // ---------------------------------------------------------------- state and lag

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state;
        if (state != State.CONNECTED) {
            lagMillis = -1;
        }
        onUi(() -> {
            view.stateChanged(this);
            view.lagChanged(this);
        });
    }

    /** Last measured lag in ms, or -1 when unknown / not connected. */
    public long getLagMillis() {
        return lagMillis;
    }

    /** Sends a lag PING now (when connected). */
    public void sendLagPing() {
        Client current = client;
        if (current != null && state == State.CONNECTED) {
            current.sendRawLine(LagMeter.pingLine(System.currentTimeMillis()));
        }
    }

    /** Handles a PONG parameter; returns true if it answered our lag PING. */
    public boolean pongReceived(String parameter) {
        java.util.OptionalLong lag = LagMeter.parse(parameter, System.currentTimeMillis());
        if (lag.isPresent()) {
            lagMillis = lag.getAsLong();
            onUi(() -> view.lagChanged(this));
            return true;
        }
        return false;
    }

    /** Measures the lag every {@value LagMeter#INTERVAL_SECONDS} seconds. */
    public void startLagMeter(ScheduledExecutorService scheduler) {
        lagTask = scheduler.scheduleWithFixedDelay(this::sendLagPing, LagMeter.INTERVAL_SECONDS,
                LagMeter.INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    /** Shows a line in the server tab and every joined channel. */
    public void broadcast(String text) {
        onUi(() -> {
            addNow(ConversationKey.server(), event(text));
            for (ConversationKey key : new ArrayList<>(conversations)) {
                if (key.isChannel()) {
                    addNow(key, event(text));
                }
            }
        });
    }

    public void channelJoined(String channel) {
        joinedChannels.add(channel);
        onUi(() -> {
            ConversationKey key = ConversationKey.channel(channel);
            boolean isNew = !buffers.containsKey(key);
            append(key, open(key), event("Dołączyłeś do kanału " + channel));
            view.usersChanged(this, channel);
            if (isNew && conversations.stream().filter(ConversationKey::isChannel).count() == 1) {
                view.focus(this, key); // show the first channel automatically
            }
        });
    }

    public void channelLeft(String channel, String text) {
        joinedChannels.removeIf(name -> name.equalsIgnoreCase(channel));
        onUi(() -> {
            addNow(ConversationKey.server(), event(text));
            ConversationKey key = ConversationKey.channel(channel);
            close(key);
        });
    }

    /** Removes a channel or private conversation from the list (UI thread). */
    public void close(ConversationKey key) {
        if (key.getKind() == ConversationKey.Kind.SERVER) {
            return;
        }
        buffers.remove(key);
        conversations.remove(key);
        unread.clear(key.id());
        view.conversationsChanged(this);
    }

    /** Opens a private conversation (UI thread). */
    public ConversationKey openQuery(String nick) {
        ConversationKey key = ConversationKey.query(nick);
        open(key);
        return key;
    }

    public void usersChanged(String channel) {
        onUi(() -> view.usersChanged(this, channel));
    }

    public void topicChanged(String channel, String topic) {
        onUi(() -> view.topicChanged(this, channel, topic));
    }

    public void connected(String serverName) {
        onUi(() -> view.serverNameChanged(this, serverName));
    }

    public void nickChanged(String oldNick, String newNick) {
        onUi(() -> {
            ConversationKey oldKey = ConversationKey.query(oldNick);
            ConversationKey newKey = ConversationKey.query(newNick);
            ObservableList<Message> buffer = buffers.get(oldKey);
            if (buffer != null && !buffers.containsKey(newKey)) {
                buffers.remove(oldKey);
                buffers.put(newKey, buffer);
                conversations.set(conversations.indexOf(oldKey), newKey);
                unread.rename(oldKey.id(), newKey.id());
                append(newKey, buffer, event(oldNick + " jest teraz znany jako " + newNick));
                view.conversationsChanged(this);
            }
        });
    }

    /** Clears unread counts of a conversation that was put on screen (UI thread). */
    public void markRead(ConversationKey key) {
        if (unread.unread(key.id()) > 0) {
            unread.clear(key.id());
            view.conversationsChanged(this);
        }
    }

    /**
     * Asks the server for a channel's ban list. Re-enabling Kitteh's mode info tracking
     * makes it request the list again; the reply arrives as a ChannelModeInfoListEvent.
     */
    public void requestBanList(String channelName) {
        Client current = client;
        if (current == null) {
            return;
        }
        channel(channelName).ifPresent(target -> current.getServerInfo().getChannelMode('b').ifPresent(banMode -> {
            pendingBanLists.add(channelName.toLowerCase(java.util.Locale.ROOT));
            target.setModeInfoTracking(banMode, false);
            target.setModeInfoTracking(banMode, true);
        }));
    }

    public void banListReceived(String channelName, List<ModeInfo> bans) {
        if (pendingBanLists.remove(channelName.toLowerCase(java.util.Locale.ROOT))) {
            onUi(() -> view.showBanList(this, channelName, bans));
        }
    }

    // ---------------------------------------------------------------- lifecycle

    /** Disconnects for good (no reconnect) and flushes the logs. */
    public void shutdown(String reason) {
        reconnectPolicy.setEnabled(false);
        ScheduledFuture<?> task = lagTask;
        if (task != null) {
            task.cancel(false);
        }
        state = State.DISCONNECTED;
        lagMillis = -1;
        Client current = client;
        if (current != null) {
            try {
                current.shutdown(reason);
            } catch (RuntimeException e) {
                logger.warn("Error while disconnecting from {}: {}", server.getName(), e.toString());
            }
        }
        closed = true;
        log.flush();
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public String toString() {
        return server.getName();
    }
}
