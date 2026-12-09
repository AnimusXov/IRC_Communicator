package org.irccom.controller;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXListCell;
import com.jfoenix.controls.JFXListView;
import com.jfoenix.controls.JFXTabPane;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.App;
import org.irccom.chat.Highlight;
import org.irccom.chat.IgnoreList;
import org.irccom.chat.InputHistory;
import org.irccom.chat.NickCompleter;
import org.irccom.chat.UnreadTracker;
import org.irccom.controller.custom.MessageCell;
import org.irccom.controller.factory.DialogWindowFactory;
import org.irccom.controller.factory.JFXDialogFactory;
import org.irccom.controller.factory.MessageCompomentFactory;
import org.irccom.controller.factory.SceneFactory;
import org.irccom.controller.model.PrefixUser;
import org.irccom.controller.preset.Config;
import org.irccom.helper.Validator;
import org.irccom.irc.ChannelModes;
import org.irccom.irc.CommandContext;
import org.irccom.irc.Connect;
import org.irccom.irc.IrcActions;
import org.irccom.irc.KittehIrcActions;
import org.irccom.irc.ReconnectPolicy;
import org.irccom.irc.UserCommand;
import org.irccom.irc.listener.ConnectionListener;
import org.irccom.irc.listener.IRCHandler;
import org.irccom.irc.model.Message;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.User;
import org.kitteh.irc.client.library.element.mode.ModeInfo;
import org.kitteh.irc.client.library.element.mode.ModeStatus;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Chat window. Holds one message buffer per channel and per private conversation
 * (keyed by lower-case name), shows the selected one, and implements
 * {@link CommandContext} for slash commands.
 * <p>
 * Methods called from IRC event threads ({@code channelMessage}, {@code serverLine}, ...)
 * hand the work to the FX thread; all buffers are only touched on the FX thread.
 */
public class MainWindowController implements CommandContext {

    private static final Logger logger = LogManager.getLogger(MainWindowController.class);
    private static final int BUFFER_LIMIT = 2000;

    private final JFXDialogFactory dialogFactory = new JFXDialogFactory(this);

    public Label labelRightBottom;
    public Label labelLeftBottom;
    public Label serverNameLabel;
    public Label usersTableLabel;
    public Label motdLabel;
    public Label channelNameLabel;
    public JFXTabPane upperTabPane;
    public Button addNewChannelButton;
    public MenuBar toolbar;
    public BorderPane borderPane;
    public StackPane stackRootPane;
    public MenuItem preferenceMenuItem;
    @FXML
    public JFXListView<Message> messageJFXListView;
    @FXML
    public ListView<String> channelsList;
    @FXML
    public JFXListView<PrefixUser> userList;
    @FXML
    public TextField typeField;

    private final Tab serverTab = new Tab();
    private final Tab channelTab = new Tab();

    private final ObservableList<Message> serverMessages = FXCollections.observableArrayList();
    private final ObservableList<Message> emptyMessages = FXCollections.observableArrayList();
    private final ObservableList<String> channelObsList = FXCollections.observableArrayList();
    private final Map<String, ObservableList<Message>> channelBuffers = new HashMap<>();
    private final Map<String, ObservableList<Message>> queryBuffers = new HashMap<>();
    private final Map<String, Tab> queryTabs = new HashMap<>();
    private final Set<String> joinedNames = ConcurrentHashMap.newKeySet();
    /** Display name of the channel shown in the "Kanał" tab, or null. */
    private String currentChannelName;

    private final UnreadTracker unread = new UnreadTracker();
    private final IgnoreList ignoreList = new IgnoreList();
    private final InputHistory history = new InputHistory();
    private final NickCompleter completer = new NickCompleter();
    private final ReconnectPolicy reconnectPolicy = new ReconnectPolicy();
    private final IrcActions irc = new KittehIrcActions(() -> Connect.client, reconnectPolicy);
    // channels whose ban list was requested from the menu
    private final Set<String> pendingBanLists = ConcurrentHashMap.newKeySet();

    private final Config config = new Config();
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML
    public void initialize() {
        config.init();
        setupDefaultTabs();
        messageJFXListView.setCellFactory(view -> new MessageCell());
        messageJFXListView.setItems(serverMessages);
        setupUserList();
        setupChannelList();
        setupInputField();
        beginClock();
        upperTabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> showTab(newTab));
        Client client = client();
        if (client != null) {
            client.getEventManager().registerEventListener(new IRCHandler(this));
            client.getEventManager().registerEventListener(new ConnectionListener(this, reconnectPolicy));
        }
        typeField.requestFocus();
    }

    private Client client() {
        return Connect.client;
    }

    public Client getClient() {
        return client();
    }

    public String time() {
        return LocalDateTime.now().format(formatter);
    }

    private static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ tabs

    private void setupDefaultTabs() {
        upperTabPane.setTabMinHeight(45);
        upperTabPane.setTabMaxHeight(45);
        serverTab.setText("Serwer");
        channelTab.setText("Kanał");
        serverTab.setClosable(false);
        channelTab.setClosable(false);
        upperTabPane.getTabs().addAll(serverTab, channelTab);
    }

    private void showTab(Tab tab) {
        if (tab == null) {
            return;
        }
        completer.reset();
        if (tab == serverTab) {
            messageJFXListView.setItems(serverMessages);
            channelNameLabel.setText("");
            usersTableLabel.setText("");
            userList.setVisible(false);
        } else if (tab == channelTab) {
            ObservableList<Message> buffer = currentChannelName == null ? null : channelBuffers.get(key(currentChannelName));
            messageJFXListView.setItems(buffer == null ? emptyMessages : buffer);
            userList.setVisible(buffer != null);
            if (buffer != null) {
                channelNameLabel.setText(currentChannelName);
                markRead(currentChannelName);
                refreshUserList();
            }
        } else {
            String nick = (String) tab.getUserData();
            ObservableList<Message> buffer = queryBuffers.get(key(nick));
            messageJFXListView.setItems(buffer == null ? emptyMessages : buffer);
            channelNameLabel.setText("");
            usersTableLabel.setText("");
            userList.setVisible(false);
            unread.clear(nick);
            updateBadge(tab, nick);
        }
        scrollToEnd();
    }

    private void scrollToEnd() {
        int size = messageJFXListView.getItems().size();
        if (size > 0) {
            messageJFXListView.scrollTo(size - 1);
        }
    }

    private boolean isDisplayedChannel(String channel) {
        return upperTabPane.getSelectionModel().getSelectedItem() == channelTab
                && currentChannelName != null && key(currentChannelName).equals(key(channel));
    }

    private boolean isDisplayedQuery(String nick) {
        Tab selected = upperTabPane.getSelectionModel().getSelectedItem();
        return selected != null && selected.getUserData() != null && key((String) selected.getUserData()).equals(key(nick));
    }

    private void markRead(String channel) {
        unread.clear(channel);
        channelsList.refresh();
        updateBadge(channelTab, channel);
    }

    /** Shows "(n)" next to a tab title; red for mentions. */
    private void updateBadge(Tab tab, String conversation) {
        int count = unread.unread(conversation);
        if (count == 0) {
            tab.setGraphic(null);
            return;
        }
        Label badge = new Label(String.valueOf(count));
        badge.setStyle("-fx-background-color: " + (unread.mentioned(conversation) ? "#d32f2f" : "#ff9800")
                + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 0 5 0 5; -fx-background-radius: 8;");
        tab.setGraphic(badge);
    }

    // ------------------------------------------------------------------ buffers

    private static boolean countsAsUnread(Message message) {
        return message.getKind() != Message.Kind.EVENT;
    }

    private void append(ObservableList<Message> buffer, Message message) {
        buffer.add(message);
        if (buffer.size() > BUFFER_LIMIT) {
            buffer.remove(0, buffer.size() - BUFFER_LIMIT);
        }
        if (messageJFXListView.getItems() == buffer) {
            scrollToEnd();
        }
    }

    private void addToChannel(String channel, Message message) {
        ObservableList<Message> buffer = channelBuffers.get(key(channel));
        if (buffer == null) {
            return;
        }
        append(buffer, message);
        if (!isDisplayedChannel(channel) && countsAsUnread(message)) {
            unread.add(channel, message.isHighlight());
            channelsList.refresh();
            if (currentChannelName != null && key(currentChannelName).equals(key(channel))) {
                updateBadge(channelTab, channel);
            }
        }
    }

    private void addToServer(Message message) {
        append(serverMessages, message);
    }

    /** Adds to a private conversation; with {@code open} false only if its tab already exists. */
    private boolean addToQuery(String nick, Message message, boolean open) {
        if (!queryBuffers.containsKey(key(nick))) {
            if (!open) {
                return false;
            }
            ensureQuery(nick, false);
        }
        Tab tab = queryTabs.get(key(nick));
        if (!upperTabPane.getTabs().contains(tab)) {
            upperTabPane.getTabs().add(tab);
        }
        append(queryBuffers.get(key(nick)), message);
        if (!isDisplayedQuery(nick) && countsAsUnread(message)) {
            unread.add(nick, true); // private messages always count as mentions
            updateBadge(tab, nick);
        }
        return true;
    }

    private void ensureQuery(String nick, boolean select) {
        Tab tab = queryTabs.get(key(nick));
        if (tab == null) {
            tab = new Tab(nick);
            tab.setUserData(nick);
            queryTabs.put(key(nick), tab);
            queryBuffers.put(key(nick), FXCollections.observableArrayList());
        }
        if (!upperTabPane.getTabs().contains(tab)) {
            upperTabPane.getTabs().add(tab);
        }
        if (select) {
            upperTabPane.getSelectionModel().select(tab);
        }
    }

    /** The buffer of the selected tab (server buffer when nothing else is shown). */
    private ObservableList<Message> activeBuffer() {
        ObservableList<Message> items = messageJFXListView.getItems();
        return items == null || items == emptyMessages ? serverMessages : items;
    }

    private Message event(String text) {
        return Message.of(Message.Kind.EVENT, null, text, time());
    }

    // ------------------------------------------------------------------ channel list

    private void setupChannelList() {
        channelsList.setItems(channelObsList);
        channelsList.setCellFactory(view -> new ListCell<String>() {
            private final ContextMenu menu = new ContextMenu();
            private final MenuItem leave = new MenuItem();

            {
                leave.setOnAction(event -> {
                    if (getItem() != null) {
                        runSafely(() -> irc.part(getItem(), ""));
                    }
                });
                menu.getItems().add(leave);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    setContextMenu(null);
                    return;
                }
                setText(item + unread.badge(item));
                if (unread.mentioned(item)) {
                    setStyle("-fx-text-fill: #d32f2f; -fx-font-weight: bold;");
                } else if (unread.unread(item) > 0) {
                    setStyle("-fx-font-weight: bold;");
                } else {
                    setStyle("");
                }
                leave.setText("Odłącz \"" + item + "\"");
                setContextMenu(menu);
            }
        });
        channelsList.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                String selected = channelsList.getSelectionModel().getSelectedItem();
                if (selected != null && channelBuffers.containsKey(key(selected))) {
                    selectChannel(selected);
                }
            }
        });
    }

    private void selectChannel(String name) {
        currentChannelName = name;
        motdLabel.setText(topic(name).orElse(""));
        if (upperTabPane.getSelectionModel().getSelectedItem() == channelTab) {
            showTab(channelTab);
        } else {
            upperTabPane.getSelectionModel().select(channelTab);
        }
    }

    /** Fresh state of the channel shown in the "Kanał" tab. */
    public Optional<Channel> channelState() {
        Client client = client();
        if (client == null || currentChannelName == null) {
            return Optional.empty();
        }
        return client.getChannel(currentChannelName);
    }

    // ------------------------------------------------------------------ user list

    private static char prefixOf(Channel channel, User user) {
        return channel.getUserModes(user)
                .filter(modes -> !modes.isEmpty())
                .map(modes -> modes.first().getNickPrefix())
                .orElse(' ');
    }

    private void refreshUserList() {
        Optional<Channel> channel = channelState();
        if (!channel.isPresent()) {
            userList.setItems(FXCollections.observableArrayList());
            usersTableLabel.setText("");
            return;
        }
        List<PrefixUser> users = channel.get().getUsers().stream()
                .map(user -> new PrefixUser(user, prefixOf(channel.get(), user)))
                .sorted(Comparator.<PrefixUser>comparingInt(u -> Config.metaMap.getOrDefault(u.getPrefix(), 0)).reversed()
                        .thenComparing(u -> u.getUser().getNick(), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
        userList.setItems(FXCollections.observableArrayList(users));
        usersTableLabel.setText(users.size() + " Użytkowników");
    }

    private void setupUserList() {
        MenuItem privateMessage = new MenuItem("Prywatna wiadomość");
        MenuItem whoIs = new MenuItem("Informacje o użytkowniku");
        MenuItem kick = new MenuItem("Wyrzuć");
        MenuItem ban = new MenuItem("Zbanuj");
        MenuItem op = new MenuItem("Nadaj uprawnienia operatora");
        ContextMenu menu = new ContextMenu(privateMessage, whoIs, kick, ban, op);
        userList.setCellFactory(view -> {
            Text nickname = new Text();
            TextFlow flow = new TextFlow(nickname);
            JFXListCell<PrefixUser> cell = new JFXListCell<PrefixUser>() {
                @Override
                public void updateItem(PrefixUser item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(null);
                    if (empty || item == null) {
                        setGraphic(null);
                        return;
                    }
                    nickname.setStyle("-fx-fill:" + Config.userColorMap.get(item.getPrefix()) + ";-fx-font-weight:bold;");
                    nickname.setText(String.valueOf(item.getPrefix()).trim() + item.getUser().getNick());
                    setGraphic(flow);
                }
            };
            cell.setOnContextMenuRequested(e -> {
                if (cell.getItem() == null) {
                    return;
                }
                User user = cell.getItem().getUser();
                privateMessage.setOnAction(event -> ensureQuery(user.getNick(), true));
                whoIs.setOnAction(event -> runSafely(() -> irc.whois(user.getNick())));
                kick.setOnAction(event -> channelState().ifPresent(channel ->
                        runSafely(() -> irc.kick(channel.getName(), user.getNick(), ""))));
                ban.setOnAction(event -> banAndKick(user));
                op.setOnAction(event -> channelState().ifPresent(channel ->
                        client().getServerInfo().getChannelUserMode('o').ifPresent(mode ->
                                channel.commands().mode().add(ModeStatus.Action.ADD, mode, user).execute())));
                menu.show(cell, e.getScreenX(), e.getScreenY());
            });
            return cell;
        });
    }

    // Bans nick!*@host (nick!*@* if the host is unknown) and kicks the user
    private void banAndKick(User user) {
        channelState().ifPresent(channel -> runSafely(() -> {
            irc.ban(channel.getName(), user.getNick());
            irc.kick(channel.getName(), user.getNick(), "");
        }));
    }

    // ------------------------------------------------------------------ input

    private void setupInputField() {
        typeField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            switch (event.getCode()) {
                case TAB:
                    NickCompleter.Result result = completer.complete(typeField.getText(), typeField.getCaretPosition(),
                            completionCandidates());
                    if (result != null) {
                        typeField.setText(result.text);
                        typeField.positionCaret(result.caret);
                    }
                    event.consume();
                    break;
                case UP:
                    typeField.setText(history.previous(typeField.getText()));
                    typeField.end();
                    event.consume();
                    break;
                case DOWN:
                    typeField.setText(history.next());
                    typeField.end();
                    event.consume();
                    break;
                case SHIFT:
                case CONTROL:
                case ALT:
                    break;
                default:
                    completer.reset();
                    break;
            }
        });
    }

    private List<String> completionCandidates() {
        List<String> nicks = new ArrayList<>();
        if (channelState().isPresent() && upperTabPane.getSelectionModel().getSelectedItem() == channelTab) {
            nicks.addAll(channelState().get().getNicknames());
        }
        currentQuery().ifPresent(nicks::add);
        Client client = client();
        if (client != null) {
            nicks.remove(client.getNick());
        }
        return nicks;
    }

    // Sending input from input field to the server (TextField onAction fires on Enter)
    @FXML
    private void onEnterKeyPress() {
        String line = typeField.getText();
        if (line == null || line.trim().isEmpty()) {
            return;
        }
        history.add(line);
        typeField.clear();
        completer.reset();
        if (line.startsWith("/") && !line.startsWith("//")) {
            UserCommand.run(line, this);
            return;
        }
        String text = line.startsWith("//") ? line.substring(1) : line; // "//" sends a line starting with "/"
        Optional<String> target = activeTarget();
        if (!target.isPresent()) {
            echo("Wybierz kanał lub prywatną rozmowę, aby wysłać wiadomość (albo użyj /msg)");
            return;
        }
        if (runSafely(() -> irc.sendMessage(target.get(), text))) {
            echoMessage(target.get(), text);
        }
    }

    /** Runs an IRC action, reporting failures (e.g. not connected) locally. */
    private boolean runSafely(Runnable action) {
        try {
            action.run();
            return true;
        } catch (IllegalArgumentException | IllegalStateException e) {
            echo(e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------ CommandContext

    @Override
    public IrcActions irc() {
        return irc;
    }

    @Override
    public Optional<String> currentChannel() {
        return upperTabPane.getSelectionModel().getSelectedItem() == channelTab
                ? Optional.ofNullable(currentChannelName) : Optional.empty();
    }

    @Override
    public Optional<String> currentQuery() {
        Tab selected = upperTabPane.getSelectionModel().getSelectedItem();
        return selected == null || selected.getUserData() == null ? Optional.empty() : Optional.of((String) selected.getUserData());
    }

    @Override
    public String ownNick() {
        Client client = client();
        return client == null ? "" : client.getNick();
    }

    @Override
    public Optional<String> topic(String channel) {
        Client client = client();
        return client == null ? Optional.empty() : client.getChannel(channel).flatMap(c -> c.getTopic().getValue());
    }

    @Override
    public void echo(String text) {
        append(activeBuffer(), event(text));
    }

    @Override
    public void echoMessage(String target, String text) {
        Message message = ownMessage(Message.Kind.MESSAGE, target, text);
        if (channelBuffers.containsKey(key(target))) {
            addToChannel(target, message);
        } else if (!addToQuery(target, message, false)) {
            echo("-> " + target + ": " + text);
        }
    }

    @Override
    public void echoAction(String target, String text) {
        Message message = ownMessage(Message.Kind.ACTION, target, text);
        if (channelBuffers.containsKey(key(target))) {
            addToChannel(target, message);
        } else {
            addToQuery(target, message, true);
        }
    }

    @Override
    public void openQuery(String nick) {
        ensureQuery(nick, true);
    }

    @Override
    public IgnoreList ignoreList() {
        return ignoreList;
    }

    private Message ownMessage(Message.Kind kind, String target, String text) {
        Message message = Message.of(kind, ownNick(), text, time());
        Client client = client();
        if (client != null) {
            Optional<Channel> channel = client.getChannel(target);
            client.getUser().ifPresent(self ->
                    message.setPrefixUser(new PrefixUser(self, channel.map(c -> prefixOf(c, self)).orElse(' '))));
        }
        if (kind == Message.Kind.MESSAGE && Validator.isUrlValid(text)) {
            try {
                message.setImage(new MessageCompomentFactory().getImageFromWeb(text));
                message.setHasImage(message.getImage() != null);
            } catch (IOException | RuntimeException e) {
                logger.warn("Could not load image preview for {}: {}", text, e.toString());
            }
        }
        return message;
    }

    // ------------------------------------------------------------------ called from IRC threads

    public void serverLine(String text) {
        Platform.runLater(() -> addToServer(event(text)));
    }

    public void serverMessage(Message message) {
        Platform.runLater(() -> addToServer(message));
    }

    public void onConnected(String serverName) {
        Platform.runLater(() -> serverNameLabel.setText(serverName));
    }

    /** The client finished joining a channel (also after a reconnect). */
    public void channelJoined(String channel) {
        Platform.runLater(() -> {
            if (!channelBuffers.containsKey(key(channel))) {
                channelBuffers.put(key(channel), FXCollections.observableArrayList());
                channelObsList.add(channel);
            }
            joinedNames.add(channel);
            addToChannel(channel, event("Dołączyłeś do kanału " + channel));
            if (currentChannelName == null) {
                selectChannel(channel);
            } else if (key(currentChannelName).equals(key(channel))) {
                refreshUserList();
                motdLabel.setText(topic(channel).orElse(""));
            }
        });
    }

    /** The client left a channel (part or kick). */
    public void channelLeft(String channel, String text) {
        Platform.runLater(() -> {
            addToServer(event(text));
            channelBuffers.remove(key(channel));
            channelObsList.removeIf(name -> key(name).equals(key(channel)));
            joinedNames.removeIf(name -> key(name).equals(key(channel)));
            unread.clear(channel);
            if (currentChannelName != null && key(currentChannelName).equals(key(channel))) {
                currentChannelName = null;
                motdLabel.setText("");
                channelNameLabel.setText("");
                updateBadge(channelTab, channel);
                userList.setItems(FXCollections.observableArrayList());
                upperTabPane.getSelectionModel().select(serverTab);
                showTab(upperTabPane.getSelectionModel().getSelectedItem());
            }
        });
    }

    public void channelEvent(String channel, String text) {
        Platform.runLater(() -> addToChannel(channel, event(text)));
    }

    /** A message from someone else in a channel; highlighted when it mentions our nick. */
    public void channelMessage(String channel, Message message) {
        message.setHighlight(Highlight.mentions(message.getMessage(), ownNick()));
        Platform.runLater(() -> addToChannel(channel, message));
    }

    public void queryMessage(String nick, Message message) {
        Platform.runLater(() -> addToQuery(nick, message, true));
    }

    /** Shown in the conversation with {@code nick} if it is open, otherwise in the server tab. */
    public void queryOrServer(String nick, Message message) {
        Platform.runLater(() -> {
            if (!addToQuery(nick, message, false)) {
                addToServer(message);
            }
        });
    }

    public void queryEvent(String nick, String text) {
        Platform.runLater(() -> addToQuery(nick, event(text), false));
    }

    public void usersChanged(String channel) {
        Platform.runLater(() -> {
            if (currentChannelName != null && key(currentChannelName).equals(key(channel))) {
                refreshUserList();
            }
        });
    }

    public void topicChanged(String channel, String topic) {
        Platform.runLater(() -> {
            if (currentChannelName != null && key(currentChannelName).equals(key(channel))) {
                motdLabel.setText(topic);
            }
        });
    }

    public void nickChanged(String oldNick, String newNick) {
        Platform.runLater(() -> {
            Tab tab = queryTabs.remove(key(oldNick));
            if (tab != null && !queryTabs.containsKey(key(newNick))) {
                tab.setText(newNick);
                tab.setUserData(newNick);
                queryTabs.put(key(newNick), tab);
                queryBuffers.put(key(newNick), queryBuffers.remove(key(oldNick)));
                unread.rename(oldNick, newNick);
                addToQuery(newNick, event(oldNick + " jest teraz znany jako " + newNick), false);
            } else if (tab != null) {
                queryTabs.put(key(oldNick), tab);
            }
            if (currentChannelName != null) {
                refreshUserList();
            }
        });
    }

    /** Names of the channels open in the window (safe to call from any thread). */
    public List<String> joinedChannels() {
        return new ArrayList<>(joinedNames);
    }

    /** Shows a line in the server tab and every joined channel (connection state changes). */
    public void broadcast(String text) {
        Platform.runLater(() -> {
            addToServer(event(text));
            for (String channel : channelObsList) {
                addToChannel(channel, event(text));
            }
        });
    }

    public boolean isIgnored(String nick) {
        return ignoreList.contains(nick);
    }

    // ------------------------------------------------------------------ clock

    private void beginClock() {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        Timeline clock = new Timeline(new KeyFrame(Duration.ZERO,
                e -> labelRightBottom.setText(LocalDateTime.now().format(format))), new KeyFrame(Duration.seconds(1)));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();
    }

    // ------------------------------------------------------------------ menus and dialogs

    // Add a new channel via dialog
    @FXML
    private void handleNewChannelButton(ActionEvent event) {
        JFXButton button = new JFXButton("Dodaj");
        button.setStyle("-fx-background-color: #29b6f6");
        dialogFactory.createJFXDialog(stackRootPane, borderPane, Collections.singletonList(button), "Dodaj nowy kanał",
                "Wprowadź nazwę #kanału", 1);
    }

    // Open colour preference window
    @FXML
    private void onPreferencesMenuItemClicked(ActionEvent event) throws IOException {
        new SceneFactory().openNewWindow("settings.fxml", "Preferencje");
    }

    // Exit the application
    @FXML
    private void onExitMenuItemClicked(ActionEvent event) {
        App.exit(); // App.stop() disconnects the client
    }

    // Change the topic
    @FXML
    private void onTopicMenuItemClicked(ActionEvent event) {
        if (channelState().isPresent()) {
            JFXButton button = new JFXButton("Zmień");
            button.setStyle("-fx-background-color: #29b6f6");
            dialogFactory.createJFXDialog(stackRootPane, borderPane, Collections.singletonList(button), "Ustawienia tematu", "Wprowadź temat", 2);
        }
    }

    @FXML
    private void onBannedMenuItemClicked(ActionEvent event) {
        channelState().ifPresent(channel -> client().getServerInfo().getChannelMode('b').ifPresent(banMode -> {
            // re-enabling tracking makes Kitteh request the list again; the reply arrives
            // as a ChannelModeInfoListEvent (see IRCHandler.onModeInfoList)
            pendingBanLists.add(channel.getLowerCaseName());
            channel.setModeInfoTracking(banMode, false);
            channel.setModeInfoTracking(banMode, true);
        }));
    }

    // Called from IRCHandler when a channel's ban list arrives
    public void showBanList(Channel channel, List<ModeInfo> bans) {
        if (!pendingBanLists.remove(channel.getLowerCaseName())) {
            return; // not requested from the menu
        }
        Platform.runLater(() -> dialogFactory.createBanListDialog(stackRootPane, borderPane, channel.getName(), bans));
    }

    @FXML
    private void onProtectedTopicMenuItemClicked(ActionEvent event) {
        toggleChannelMode('t');
    }

    @FXML
    private void onNoExternalMessagesMenuItemClicked(ActionEvent event) {
        toggleChannelMode('n');
    }

    @FXML
    private void onChannelKeyMenuItemClicked(ActionEvent event) {
        if (channelState().isPresent()) {
            JFXButton button = new JFXButton("Zmień");
            button.setStyle("-fx-background-color: #29b6f6");
            dialogFactory.createJFXDialog(stackRootPane, borderPane, Collections.singletonList(button), "Hasło kanału",
                    "Wprowadź hasło (puste usuwa hasło)", 3);
        }
    }

    // Sets or removes the channel key (+k); an empty key removes it
    public void setChannelKey(String key) {
        channelState().ifPresent(channel -> client().getServerInfo().getChannelMode('k').ifPresent(keyMode -> {
            if (key.isEmpty()) {
                // many servers require the current key (or any value) to remove it
                String current = channel.getModes().getByMode('k').stream()
                        .map(status -> status.getParameter().orElse("*"))
                        .findFirst().orElse("*");
                channel.commands().mode().add(ModeStatus.Action.REMOVE, keyMode, current).execute();
            } else if (ChannelModes.isValidKey(key)) {
                channel.commands().mode().add(ModeStatus.Action.ADD, keyMode, key).execute();
            } else {
                echo("Hasło kanału nie może zawierać spacji ani przecinków");
            }
        }));
    }

    // Switches a flag mode such as +t or +n on the current channel
    private void toggleChannelMode(char mode) {
        channelState().ifPresent(channel -> {
            boolean isSet = channel.getModes().containsMode(mode);
            client().getServerInfo().getChannelMode(mode).ifPresent(channelMode ->
                    channel.commands().mode().add(isSet ? ModeStatus.Action.REMOVE : ModeStatus.Action.ADD, channelMode).execute());
        });
    }

    @FXML
    private void onAboutMenuItemClicked(ActionEvent event) {
        DialogWindowFactory.showInfo("O programie", "IRC Communicator\nKlient IRC napisany w Javie (JavaFX).");
    }

    @FXML
    private void onRegisterMenuItemClicked(ActionEvent event) {
        JFXButton button = new JFXButton("Zarejestruj");
        JFXButton button2 = new JFXButton("Potwierdź");
        button.setStyle("-fx-background-color: #29b6f6; -fx-text-fill: white;");
        button2.setStyle("-fx-background-color: #29b6f6; -fx-text-fill: white;");
        dialogFactory.createJFXRegisterDialog(stackRootPane, borderPane, Collections.singletonList(button),
                Collections.singletonList(button2), "Rejestracja konta", "Wypełnij wszystkie pola", 2);
    }
}
