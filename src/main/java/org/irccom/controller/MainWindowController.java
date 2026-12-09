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
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.App;
import org.irccom.chat.IgnoreList;
import org.irccom.chat.InputHistory;
import org.irccom.chat.NickCompleter;
import org.irccom.connection.ConnectionManager;
import org.irccom.connection.ConnectionView;
import org.irccom.connection.ConversationKey;
import org.irccom.connection.ServerConnection;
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
import org.irccom.irc.IrcActions;
import org.irccom.irc.UserCommand;
import org.irccom.irc.model.Message;
import org.irccom.logs.LogRedactor;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.User;
import org.kitteh.irc.client.library.element.mode.ModeInfo;
import org.kitteh.irc.client.library.element.mode.ModeStatus;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The chat window. One tab per server connection at the top; the list on the left shows
 * the selected connection's server tab, channels and private conversations. Commands,
 * menus and the input field act on the selected connection and conversation.
 * <p>
 * The message buffers live in {@link ServerConnection}; this class only decides what is
 * on screen ({@link ConnectionView}) and implements {@link CommandContext}. All methods
 * run on the FX thread.
 */
public class MainWindowController implements CommandContext, ConnectionView, ConnectionManager.Listener {

    private static final Logger logger = LogManager.getLogger(MainWindowController.class);

    /** Used when no server is selected: every action reports that there is no connection. */
    private static final IrcActions NOT_CONNECTED = (IrcActions) Proxy.newProxyInstance(
            IrcActions.class.getClassLoader(), new Class<?>[]{IrcActions.class}, (proxy, method, args) -> {
                throw new IllegalArgumentException("Brak połączenia z serwerem");
            });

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
    public ListView<ConversationKey> channelsList;
    @FXML
    public JFXListView<PrefixUser> userList;
    @FXML
    public TextField typeField;

    private final ObservableList<Message> localMessages = FXCollections.observableArrayList();
    private final ObservableList<ConversationKey> noConversations = FXCollections.observableArrayList();
    private final Map<ServerConnection, Tab> tabs = new HashMap<>();
    private final Map<ServerConnection, ConversationKey> lastViewed = new HashMap<>();
    private ServerConnection current;
    private ConversationKey currentKey = ConversationKey.server();
    private boolean switching;

    private final IgnoreList noIgnores = new IgnoreList();
    private final InputHistory history = new InputHistory();
    private final NickCompleter completer = new NickCompleter();
    private final Config config = new Config();

    @FXML
    public void initialize() {
        config.init();
        upperTabPane.setTabMinHeight(45);
        upperTabPane.setTabMaxHeight(45);
        messageJFXListView.setCellFactory(view -> new MessageCell());
        messageJFXListView.setItems(localMessages);
        setupUserList();
        setupConversationList();
        setupInputField();
        beginClock();
        upperTabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab != null) {
                showConnection((ServerConnection) newTab.getUserData());
            }
        });
        ConnectionManager manager = App.connections();
        manager.addListener(this);
        manager.all().forEach(this::addConnectionTab);
        typeField.requestFocus();
    }

    // ------------------------------------------------------------------ connections (tabs)

    @Override
    public void connectionAdded(ServerConnection connection) {
        Platform.runLater(() -> addConnectionTab(connection));
    }

    @Override
    public void connectionRemoved(ServerConnection connection) {
        Platform.runLater(() -> {
            connection.setView(null);
            Tab tab = tabs.remove(connection);
            lastViewed.remove(connection);
            if (tab != null) {
                upperTabPane.getTabs().remove(tab);
            }
            if (connection == current && upperTabPane.getTabs().isEmpty()) {
                current = null;
                channelsList.setItems(noConversations);
                messageJFXListView.setItems(localMessages);
                serverNameLabel.setText("");
                motdLabel.setText("");
                channelNameLabel.setText("");
                usersTableLabel.setText("");
                userList.setVisible(false);
            }
        });
    }

    private void addConnectionTab(ServerConnection connection) {
        if (tabs.containsKey(connection)) {
            return;
        }
        connection.setView(this);
        Tab tab = new Tab(connection.getServer().getName());
        tab.setUserData(connection);
        tab.setOnCloseRequest(event -> {
            event.consume(); // the tab is removed by connectionRemoved
            confirmDisconnect(connection);
        });
        tabs.put(connection, tab);
        upperTabPane.getTabs().add(tab);
        upperTabPane.getSelectionModel().select(tab);
    }

    /** Selects a connection's tab (used by the start screen). */
    public void selectConnection(ServerConnection connection) {
        addConnectionTab(connection);
        upperTabPane.getSelectionModel().select(tabs.get(connection));
    }

    private void showConnection(ServerConnection connection) {
        if (connection == null) {
            return;
        }
        current = connection;
        switching = true;
        channelsList.setItems(connection.conversations());
        switching = false;
        serverNameLabel.setText(connection.getServer().getName());
        show(lastViewed.getOrDefault(connection, ConversationKey.server()));
    }

    private void confirmDisconnect(ServerConnection connection) {
        if (DialogWindowFactory.showConfirmDialog("Rozłączanie",
                "Rozłączyć z serwerem " + connection.getServer().getName() + " i zamknąć jego kanały i rozmowy?")) {
            App.connections().disconnect(connection.getId(), "Bye");
        }
    }

    /** Server tab badge: unread count over all conversations of the connection. */
    private void updateTabBadge(ServerConnection connection) {
        Tab tab = tabs.get(connection);
        if (tab == null) {
            return;
        }
        int count = connection.totalUnread();
        if (count == 0) {
            tab.setGraphic(null);
            return;
        }
        Label badge = new Label(String.valueOf(count));
        badge.setStyle("-fx-background-color: " + (connection.anyMention() ? "#d32f2f" : "#ff9800")
                + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 0 5 0 5; -fx-background-radius: 8;");
        tab.setGraphic(badge);
    }

    // ------------------------------------------------------------------ conversations

    private void setupConversationList() {
        channelsList.setItems(noConversations);
        channelsList.setCellFactory(view -> new ListCell<ConversationKey>() {
            private final ContextMenu menu = new ContextMenu();
            private final MenuItem action = new MenuItem();

            {
                action.setOnAction(event -> conversationAction(getItem()));
                menu.getItems().add(action);
            }

            @Override
            protected void updateItem(ConversationKey item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || current == null) {
                    setText(null);
                    setStyle("");
                    setContextMenu(null);
                    return;
                }
                int count = current.unread().unread(item.id());
                String prefix = item.isQuery() ? "@ " : "";
                setText(prefix + item + (count == 0 ? "" : " (" + count + ")"));
                if (current.unread().mentioned(item.id())) {
                    setStyle("-fx-text-fill: #d32f2f; -fx-font-weight: bold;");
                } else if (count > 0 || item.getKind() == ConversationKey.Kind.SERVER) {
                    setStyle("-fx-font-weight: bold;");
                } else {
                    setStyle("");
                }
                switch (item.getKind()) {
                    case CHANNEL:
                        action.setText("Odłącz \"" + item + "\"");
                        break;
                    case QUERY:
                        action.setText("Zamknij rozmowę");
                        break;
                    default:
                        action.setText("Rozłącz z serwerem");
                        break;
                }
                setContextMenu(menu);
            }
        });
        channelsList.getSelectionModel().selectedItemProperty().addListener((obs, oldKey, newKey) -> {
            if (!switching && newKey != null && !newKey.equals(currentKey)) {
                show(newKey);
            }
        });
    }

    private void conversationAction(ConversationKey key) {
        if (key == null || current == null) {
            return;
        }
        switch (key.getKind()) {
            case CHANNEL:
                runSafely(() -> current.actions().part(key.getName(), ""));
                break;
            case QUERY:
                current.close(key);
                break;
            default:
                confirmDisconnect(current);
                break;
        }
    }

    /** Puts a conversation of the selected connection on screen. */
    private void show(ConversationKey key) {
        completer.reset();
        if (current == null) {
            messageJFXListView.setItems(localMessages);
            return;
        }
        ObservableList<Message> buffer = current.buffer(key);
        if (buffer == null) {
            key = ConversationKey.server();
            buffer = current.buffer(key);
        }
        currentKey = key;
        lastViewed.put(current, key);
        switching = true;
        channelsList.getSelectionModel().select(key);
        switching = false;
        messageJFXListView.setItems(buffer);
        if (key.isChannel()) {
            channelNameLabel.setText(key.getName());
            motdLabel.setText(topic(key.getName()).orElse(""));
            userList.setVisible(true);
            refreshUserList();
        } else {
            channelNameLabel.setText(key.isQuery() ? key.getName() : "");
            motdLabel.setText("");
            usersTableLabel.setText("");
            userList.setVisible(false);
        }
        current.markRead(key);
        channelsList.refresh();
        updateTabBadge(current);
        scrollToEnd();
    }

    private void scrollToEnd() {
        int size = messageJFXListView.getItems().size();
        if (size > 0) {
            messageJFXListView.scrollTo(size - 1);
        }
    }

    // ------------------------------------------------------------------ ConnectionView

    @Override
    public boolean isDisplayed(ServerConnection connection, ConversationKey key) {
        return connection == current && key.equals(currentKey);
    }

    @Override
    public void messageAdded(ServerConnection connection, ConversationKey key, Message message) {
        if (isDisplayed(connection, key)) {
            scrollToEnd();
        }
    }

    @Override
    public void conversationsChanged(ServerConnection connection) {
        updateTabBadge(connection);
        if (connection == current) {
            if (!connection.conversations().contains(currentKey)) {
                show(ConversationKey.server()); // the shown channel was left or the conversation closed
            }
            channelsList.refresh();
        }
    }

    @Override
    public void usersChanged(ServerConnection connection, String channel) {
        if (connection == current && currentKey.equals(ConversationKey.channel(channel))) {
            refreshUserList();
        }
    }

    @Override
    public void topicChanged(ServerConnection connection, String channel, String topic) {
        if (connection == current && currentKey.equals(ConversationKey.channel(channel))) {
            motdLabel.setText(topic);
        }
    }

    @Override
    public void serverNameChanged(ServerConnection connection, String name) {
        if (connection == current) {
            serverNameLabel.setText(connection.getServer().getName());
        }
    }

    @Override
    public void showBanList(ServerConnection connection, String channel, List<ModeInfo> bans) {
        dialogFactory.createBanListDialog(stackRootPane, borderPane, channel, bans);
    }

    @Override
    public void focus(ServerConnection connection, ConversationKey key) {
        if (connection == current && currentKey.getKind() == ConversationKey.Kind.SERVER) {
            show(key);
        }
    }

    // ------------------------------------------------------------------ channel state / user list

    /** Fresh state of the channel on screen, if a channel is shown. */
    public Optional<Channel> channelState() {
        if (current == null || !currentKey.isChannel()) {
            return Optional.empty();
        }
        return current.channel(currentKey.getName());
    }

    public Client getClient() {
        return current == null ? null : current.getClient();
    }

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
                privateMessage.setOnAction(event -> openQuery(user.getNick()));
                whoIs.setOnAction(event -> runSafely(() -> irc().whois(user.getNick())));
                kick.setOnAction(event -> channelState().ifPresent(channel ->
                        runSafely(() -> irc().kick(channel.getName(), user.getNick(), ""))));
                ban.setOnAction(event -> channelState().ifPresent(channel -> runSafely(() -> {
                    irc().ban(channel.getName(), user.getNick());
                    irc().kick(channel.getName(), user.getNick(), "");
                })));
                op.setOnAction(event -> channelState().ifPresent(channel ->
                        getClient().getServerInfo().getChannelUserMode('o').ifPresent(mode ->
                                channel.commands().mode().add(ModeStatus.Action.ADD, mode, user).execute())));
                menu.show(cell, e.getScreenX(), e.getScreenY());
            });
            return cell;
        });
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
        channelState().ifPresent(channel -> nicks.addAll(channel.getNicknames()));
        currentQuery().ifPresent(nicks::add);
        if (current != null) {
            nicks.remove(current.ownNick());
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
        if (runSafely(() -> irc().sendMessage(target.get(), text))) {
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

    /** Joins a channel on the selected connection (add-channel dialog). */
    public void joinChannel(String channel) {
        runSafely(() -> irc().join(channel, null));
    }

    /** Sends a message without showing or logging it (NickServ registration dialog). */
    public void sendQuietly(String target, String text) {
        runSafely(() -> irc().sendMessage(target, text));
    }

    // ------------------------------------------------------------------ CommandContext

    @Override
    public IrcActions irc() {
        return current == null ? NOT_CONNECTED : current.actions();
    }

    @Override
    public Optional<String> currentChannel() {
        return current != null && currentKey.isChannel() ? Optional.of(currentKey.getName()) : Optional.empty();
    }

    @Override
    public Optional<String> currentQuery() {
        return current != null && currentKey.isQuery() ? Optional.of(currentKey.getName()) : Optional.empty();
    }

    @Override
    public String ownNick() {
        return current == null ? "" : current.ownNick();
    }

    @Override
    public Optional<String> topic(String channel) {
        return current == null ? Optional.empty() : current.channel(channel).flatMap(c -> c.getTopic().getValue());
    }

    @Override
    public void echo(String text) {
        if (current == null) {
            localMessages.add(ServerConnection.event(text));
            return;
        }
        current.addNow(currentKey, ServerConnection.event(text));
    }

    @Override
    public void echoMessage(String target, String text) {
        if (current == null) {
            return;
        }
        // passwords for services (NickServ IDENTIFY ...) are never shown or logged
        Message message = ownMessage(Message.Kind.MESSAGE, target, LogRedactor.redactOutgoing(target, text));
        ConversationKey channel = ConversationKey.channel(target);
        ConversationKey query = ConversationKey.query(target);
        if (current.buffer(channel) != null) {
            current.addNow(channel, message);
        } else if (current.buffer(query) != null) {
            current.addNow(query, message);
        } else {
            echo("-> " + target + ": " + message.getMessage());
        }
    }

    @Override
    public void echoAction(String target, String text) {
        if (current == null) {
            return;
        }
        Message message = ownMessage(Message.Kind.ACTION, target, text);
        ConversationKey channel = ConversationKey.channel(target);
        current.addNow(current.buffer(channel) != null ? channel : ConversationKey.query(target), message);
    }

    @Override
    public void openQuery(String nick) {
        if (current != null) {
            show(current.openQuery(nick));
        }
    }

    @Override
    public IgnoreList ignoreList() {
        return current == null ? noIgnores : current.ignoreList();
    }

    private Message ownMessage(Message.Kind kind, String target, String text) {
        Message message = Message.of(kind, ownNick(), text, ServerConnection.now());
        Client client = getClient();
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

    @FXML
    private void onConnectToMenuItemClicked(ActionEvent event) throws IOException {
        App.openStartScreen();
    }

    @FXML
    private void onDisconnectMenuItemClicked(ActionEvent event) {
        if (current != null) {
            confirmDisconnect(current);
        }
    }

    // Open colour preference window
    @FXML
    private void onOpenLogFolderMenuItemClicked(ActionEvent event) {
        Path folder = App.chatLogger().getBase();
        try {
            Files.createDirectories(folder);
            App.hostServices().showDocument(folder.toUri().toString());
        } catch (IOException | RuntimeException e) {
            logger.warn("Could not open the log folder: {}", e.toString());
            DialogWindowFactory.showInfo("Folder logów", "Logi są zapisywane w folderze:\n" + folder);
        }
    }

    @FXML
    private void onPreferencesMenuItemClicked(ActionEvent event) throws IOException {
        new SceneFactory().openNewWindow("settings.fxml", "Preferencje");
    }

    // Exit the application
    @FXML
    private void onExitMenuItemClicked(ActionEvent event) {
        App.exit(); // App.stop() disconnects every server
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
        if (current != null && currentKey.isChannel()) {
            current.requestBanList(currentKey.getName());
        }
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

    // Sets or removes the channel key (+k); an empty key removes it. The key is remembered for re-joining.
    public void setChannelKey(String key) {
        channelState().ifPresent(channel -> getClient().getServerInfo().getChannelMode('k').ifPresent(keyMode -> {
            if (key.isEmpty()) {
                // many servers require the current key (or any value) to remove it
                String currentKeyValue = channel.getModes().getByMode('k').stream()
                        .map(status -> status.getParameter().orElse("*"))
                        .findFirst().orElse("*");
                channel.commands().mode().add(ModeStatus.Action.REMOVE, keyMode, currentKeyValue).execute();
                current.channelKeys().forget(channel.getName());
            } else if (ChannelModes.isValidKey(key)) {
                channel.commands().mode().add(ModeStatus.Action.ADD, keyMode, key).execute();
                current.channelKeys().remember(channel.getName(), key);
            } else {
                echo("Hasło kanału nie może zawierać spacji ani przecinków");
            }
        }));
    }

    // Switches a flag mode such as +t or +n on the current channel
    private void toggleChannelMode(char mode) {
        channelState().ifPresent(channel -> {
            boolean isSet = channel.getModes().containsMode(mode);
            getClient().getServerInfo().getChannelMode(mode).ifPresent(channelMode ->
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
