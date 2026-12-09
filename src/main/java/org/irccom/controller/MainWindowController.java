package org.irccom.controller;

import com.jfoenix.controls.JFXButton;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.App;
import org.irccom.chat.ChannelModeState;
import org.irccom.chat.IgnoreList;
import org.irccom.chat.InputHistory;
import org.irccom.chat.NickCompleter;
import org.irccom.chat.PolishPlural;
import org.irccom.connection.ConnectionManager;
import org.irccom.connection.ConnectionView;
import org.irccom.connection.ConversationKey;
import org.irccom.connection.LagMeter;
import org.irccom.connection.NavModel;
import org.irccom.connection.ServerConnection;
import org.irccom.controller.custom.MessageCell;
import org.irccom.controller.factory.DialogWindowFactory;
import org.irccom.controller.factory.JFXDialogFactory;
import org.irccom.controller.factory.MessageCompomentFactory;
import org.irccom.controller.factory.SceneFactory;
import org.irccom.controller.model.PrefixUser;
import org.irccom.controller.preset.Config;
import org.irccom.helper.Theme;
import org.irccom.helper.Validator;
import org.irccom.irc.ChannelModes;
import org.irccom.irc.CommandContext;
import org.irccom.irc.IrcActions;
import org.irccom.irc.UserCommand;
import org.irccom.irc.model.Message;
import org.irccom.logs.LogRedactor;
import org.irccom.sqlite.SettingsDao;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.User;
import org.kitteh.irc.client.library.element.mode.ChannelUserMode;
import org.kitteh.irc.client.library.element.mode.ModeInfo;
import org.kitteh.irc.client.library.element.mode.ModeStatus;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The chat window, laid out like HexChat: channel switcher (tree on the left or tabs
 * under the messages), topic bar with channel mode buttons, the message view, the user
 * list with action buttons, and the input row with nick button and lag meter.
 * <p>
 * Message buffers live in {@link ServerConnection}; this class decides what is on
 * screen ({@link ConnectionView}) and implements {@link CommandContext} for the selected
 * connection. All methods run on the FX thread.
 */
public class MainWindowController implements CommandContext, ConnectionView, ConnectionManager.Listener {

    private static final Logger logger = LogManager.getLogger(MainWindowController.class);

    static final String VIEW_TREE_KEY = "view.tree";
    static final String VIEW_USERS_KEY = "view.users";
    static final String VIEW_TOPIC_KEY = "view.topic";

    /** Used when no server is selected: every action reports that there is no connection. */
    private static final IrcActions NOT_CONNECTED = (IrcActions) Proxy.newProxyInstance(
            IrcActions.class.getClassLoader(), new Class<?>[]{IrcActions.class}, (proxy, method, args) -> {
                throw new IllegalArgumentException("Brak połączenia z serwerem");
            });

    private final JFXDialogFactory dialogFactory = new JFXDialogFactory(this);

    public StackPane stackRootPane;
    public BorderPane borderPane;
    public MenuBar toolbar;
    public MenuItem preferenceMenuItem;
    public RadioMenuItem treeModeItem;
    public RadioMenuItem tabsModeItem;
    public CheckMenuItem showUsersItem;
    public CheckMenuItem showTopicItem;
    public TreeView<NavModel.Entry> navTree;
    public HBox topicBar;
    public TextField topicField;
    public HBox modeButtons;
    public ListView<Message> messageList;
    public TabPane bottomTabs;
    public Button nickButton;
    public TextField typeField;
    public Region lagBar;
    public Label lagLabel;
    public VBox userPane;
    public Label usersHeader;
    public ListView<PrefixUser> userList;
    public GridPane userButtons;

    private final ObservableList<Message> localMessages = FXCollections.observableArrayList();
    private final Map<ServerConnection, ConversationKey> lastViewed = new HashMap<>();
    private final Map<Character, ToggleButton> modeToggles = new HashMap<>();
    private Button limitButton;
    private Button keyButton;
    private ServerConnection current;
    private ConversationKey currentKey = ConversationKey.server();
    private boolean switching;
    private String navSignature = "";

    private final IgnoreList noIgnores = new IgnoreList();
    private final InputHistory history = new InputHistory();
    private final NickCompleter completer = new NickCompleter();
    private final Config config = new Config();
    private final SettingsDao settings = new SettingsDao();

    @FXML
    public void initialize() {
        config.init();
        messageList.setCellFactory(view -> new MessageCell(this::ownNick));
        messageList.setItems(localMessages);
        setupNavigation();
        setupTopicBar();
        setupUserPane();
        setupInputField();
        loadViewSettings();
        updateLag();
        ConnectionManager manager = App.connections();
        manager.addListener(this);
        manager.all().forEach(connection -> connection.setView(this));
        rebuildNavigation();
        typeField.requestFocus();
    }

    // ------------------------------------------------------------------ view settings (Widok)

    private void loadViewSettings() {
        boolean tree = settings.getBoolean(VIEW_TREE_KEY, true);
        (tree ? treeModeItem : tabsModeItem).setSelected(true);
        showUsersItem.setSelected(settings.getBoolean(VIEW_USERS_KEY, true));
        showTopicItem.setSelected(settings.getBoolean(VIEW_TOPIC_KEY, true));
        applyViewSettings();
    }

    private void applyViewSettings() {
        boolean tree = treeModeItem.isSelected();
        setShown(navTree, tree);
        setShown(bottomTabs, !tree);
        setShown(userPane, showUsersItem.isSelected());
        setShown(topicBar, showTopicItem.isSelected());
    }

    private static void setShown(javafx.scene.Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    @FXML
    private void onSwitcherModeChanged(ActionEvent event) {
        settings.setBoolean(VIEW_TREE_KEY, treeModeItem.isSelected());
        applyViewSettings();
        selectInNavigation();
        typeField.requestFocus();
    }

    @FXML
    private void onViewOptionChanged(ActionEvent event) {
        settings.setBoolean(VIEW_USERS_KEY, showUsersItem.isSelected());
        settings.setBoolean(VIEW_TOPIC_KEY, showTopicItem.isSelected());
        applyViewSettings();
    }

    // ------------------------------------------------------------------ connections

    @Override
    public void connectionAdded(ServerConnection connection) {
        Platform.runLater(() -> {
            connection.setView(this);
            rebuildNavigation();
            if (current == null) {
                select(connection, ConversationKey.server());
            }
        });
    }

    @Override
    public void connectionRemoved(ServerConnection connection) {
        Platform.runLater(() -> {
            connection.setView(null);
            lastViewed.remove(connection);
            if (connection == current) {
                current = null;
                List<ServerConnection> rest = App.connections().all();
                if (rest.isEmpty()) {
                    showNothing();
                } else {
                    select(rest.get(0), lastViewed.getOrDefault(rest.get(0), ConversationKey.server()));
                }
            }
            rebuildNavigation();
        });
    }

    /** Shows a connection (used by the start screen). */
    public void selectConnection(ServerConnection connection) {
        connection.setView(this);
        rebuildNavigation();
        select(connection, lastViewed.getOrDefault(connection, ConversationKey.server()));
    }

    private void select(ServerConnection connection, ConversationKey key) {
        current = connection;
        show(key);
    }

    private void showNothing() {
        currentKey = ConversationKey.server();
        messageList.setItems(localMessages);
        topicField.clear();
        topicField.setDisable(true);
        refreshModes();
        refreshUserList();
        updateNickButton();
        updateLag();
    }

    private void confirmDisconnect(ServerConnection connection) {
        if (DialogWindowFactory.showConfirmDialog("Rozłączanie",
                "Rozłączyć z serwerem " + connection.getServer().getName() + " i zamknąć jego kanały i rozmowy?")) {
            App.connections().disconnect(connection.getId(), "Bye");
        }
    }

    // ------------------------------------------------------------------ channel switcher (tree / tabs)

    private void setupNavigation() {
        navTree.setRoot(new TreeItem<>());
        navTree.setCellFactory(view -> new NavTreeCell());
        navTree.getSelectionModel().selectedItemProperty().addListener((obs, oldItem, item) -> {
            if (!switching && item != null && item.getValue() != null) {
                select(item.getValue().connection, item.getValue().key);
            }
        });
        bottomTabs.setMinHeight(28);
        bottomTabs.setPrefHeight(28);
        bottomTabs.setMaxHeight(28);
        bottomTabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, tab) -> {
            if (!switching && tab != null && tab.getUserData() != null) {
                NavModel.Entry entry = (NavModel.Entry) tab.getUserData();
                select(entry.connection, entry.key);
            }
        });
    }

    /** Rebuilds the tree and the tabs when conversations were added or removed; otherwise just repaints. */
    private void rebuildNavigation() {
        List<NavModel.Entry> entries = NavModel.build(App.connections().all());
        String signature = entries.stream()
                .map(e -> System.identityHashCode(e.connection) + e.key.id())
                .collect(Collectors.joining("|"));
        if (signature.equals(navSignature)) {
            navTree.refresh();
            for (Tab tab : bottomTabs.getTabs()) {
                updateTab(tab);
            }
            return;
        }
        navSignature = signature;
        switching = true;
        TreeItem<NavModel.Entry> root = navTree.getRoot();
        root.getChildren().clear();
        TreeItem<NavModel.Entry> serverItem = null;
        bottomTabs.getTabs().clear();
        for (NavModel.Entry entry : entries) {
            TreeItem<NavModel.Entry> item = new TreeItem<>(entry);
            if (entry.isServer()) {
                item.setExpanded(true);
                root.getChildren().add(item);
                serverItem = item;
            } else if (serverItem != null) {
                serverItem.getChildren().add(item);
            }
            Tab tab = new Tab();
            tab.setUserData(entry);
            if (entry.isServer()) {
                tab.getStyleClass().add("server");
            }
            tab.setContextMenu(contextMenu(entry));
            updateTab(tab);
            bottomTabs.getTabs().add(tab);
        }
        switching = false;
        selectInNavigation();
    }

    private void updateTab(Tab tab) {
        NavModel.Entry entry = (NavModel.Entry) tab.getUserData();
        tab.setText(entry.label());
        Label count = unreadLabel(entry);
        tab.setGraphic(count.getText().isEmpty() ? null : count);
    }

    /** Selects the current conversation in the tree and the tabs without triggering a switch. */
    private void selectInNavigation() {
        switching = true;
        for (TreeItem<NavModel.Entry> server : navTree.getRoot().getChildren()) {
            if (server.getValue().matches(current, currentKey)) {
                navTree.getSelectionModel().select(server);
            }
            for (TreeItem<NavModel.Entry> child : server.getChildren()) {
                if (child.getValue().matches(current, currentKey)) {
                    navTree.getSelectionModel().select(child);
                }
            }
        }
        for (Tab tab : bottomTabs.getTabs()) {
            if (((NavModel.Entry) tab.getUserData()).matches(current, currentKey)) {
                bottomTabs.getSelectionModel().select(tab);
            }
        }
        switching = false;
    }

    private Label unreadLabel(NavModel.Entry entry) {
        ServerConnection connection = entry.connection;
        int count = entry.isServer() ? connection.unread().unread(entry.key.id()) : connection.unread().unread(entry.key.id());
        boolean mention = connection.unread().mentioned(entry.key.id());
        Label label = new Label(count == 0 ? "" : String.valueOf(count));
        label.getStyleClass().add("unread-count");
        if (mention) {
            label.getStyleClass().add("mention");
        }
        return label;
    }

    private ContextMenu contextMenu(NavModel.Entry entry) {
        ContextMenu menu = new ContextMenu();
        switch (entry.key.getKind()) {
            case CHANNEL:
                MenuItem leave = new MenuItem("Odłącz \"" + entry.key.getName() + "\"");
                leave.setOnAction(e -> runSafely(() -> entry.connection.actions().part(entry.key.getName(), "")));
                MenuItem bans = new MenuItem("Lista zbanowanych użytkowników");
                bans.setOnAction(e -> entry.connection.requestBanList(entry.key.getName()));
                menu.getItems().addAll(bans, leave);
                break;
            case QUERY:
                MenuItem close = new MenuItem("Zamknij rozmowę");
                close.setOnAction(e -> entry.connection.close(entry.key));
                menu.getItems().add(close);
                break;
            default:
                MenuItem join = new MenuItem("Dołącz do kanału…");
                join.setOnAction(e -> {
                    select(entry.connection, entry.key);
                    handleNewChannelButton(null);
                });
                MenuItem disconnect = new MenuItem("Rozłącz z serwerem");
                disconnect.setOnAction(e -> confirmDisconnect(entry.connection));
                menu.getItems().addAll(join, disconnect);
                break;
        }
        return menu;
    }

    /** Tree row: status dot (servers), name, unread count right-aligned. */
    private final class NavTreeCell extends TreeCell<NavModel.Entry> {
        @Override
        protected void updateItem(NavModel.Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            if (empty || entry == null) {
                setGraphic(null);
                setContextMenu(null);
                return;
            }
            Label name = new Label(entry.isServer() ? entry.label() : (entry.key.isQuery() ? entry.label() : entry.label()));
            name.getStyleClass().add("nav-label");
            Label count = unreadLabel(entry);
            if (!count.getText().isEmpty()) {
                name.getStyleClass().add(count.getStyleClass().contains("mention") ? "mention" : "unread");
            }
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(4);
            row.setAlignment(Pos.CENTER_LEFT);
            if (entry.isServer()) {
                name.getStyleClass().add("server");
                Region dot = new Region();
                dot.getStyleClass().addAll("status-dot", entry.connection.getState().name().toLowerCase());
                Tooltip.install(dot, new Tooltip(stateText(entry.connection.getState())));
                row.getChildren().add(dot);
            }
            row.getChildren().addAll(name, spacer, count);
            setGraphic(row);
            setContextMenu(contextMenu(entry));
        }
    }

    private static String stateText(ServerConnection.State state) {
        switch (state) {
            case CONNECTED:
                return "Połączono";
            case RECONNECTING:
                return "Ponowne łączenie…";
            case DISCONNECTED:
                return "Rozłączono";
            default:
                return "Łączenie…";
        }
    }

    @FXML
    private void onNextConversation(ActionEvent event) {
        moveConversation(1);
    }

    @FXML
    private void onPreviousConversation(ActionEvent event) {
        moveConversation(-1);
    }

    private void moveConversation(int step) {
        List<NavModel.Entry> entries = NavModel.build(App.connections().all());
        int index = NavModel.neighbour(entries, current, currentKey, step);
        if (index >= 0) {
            select(entries.get(index).connection, entries.get(index).key);
        }
    }

    @FXML
    private void onCloseConversation(ActionEvent event) {
        if (current == null) {
            return;
        }
        switch (currentKey.getKind()) {
            case CHANNEL:
                runSafely(() -> current.actions().part(currentKey.getName(), ""));
                break;
            case QUERY:
                current.close(currentKey);
                break;
            default:
                confirmDisconnect(current);
                break;
        }
    }

    // ------------------------------------------------------------------ showing a conversation

    private void show(ConversationKey key) {
        completer.reset();
        if (current == null) {
            showNothing();
            return;
        }
        ObservableList<Message> buffer = current.buffer(key);
        if (buffer == null) {
            key = ConversationKey.server();
            buffer = current.buffer(key);
        }
        currentKey = key;
        lastViewed.put(current, key);
        messageList.setItems(buffer);
        topicField.setDisable(!key.isChannel());
        topicField.setText(key.isChannel() ? topic(key.getName()).orElse("") : "");
        refreshModes();
        refreshUserList();
        updateNickButton();
        updateLag();
        current.markRead(key);
        selectInNavigation();
        rebuildNavigation();
        scrollToEnd();
    }

    private void scrollToEnd() {
        int size = messageList.getItems().size();
        if (size > 0) {
            messageList.scrollTo(size - 1);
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
        if (connection == current && !connection.conversations().contains(currentKey)) {
            show(ConversationKey.server()); // the shown channel was left or the conversation closed
        }
        rebuildNavigation();
        if (connection == current) {
            updateNickButton();
        }
    }

    @Override
    public void usersChanged(ServerConnection connection, String channel) {
        if (connection == current && currentKey.equals(ConversationKey.channel(channel))) {
            refreshUserList();
            refreshModes(); // MODE lines also arrive as user list changes
        }
        if (connection == current) {
            updateNickButton();
        }
    }

    @Override
    public void topicChanged(ServerConnection connection, String channel, String topic) {
        if (connection == current && currentKey.equals(ConversationKey.channel(channel)) && !topicField.isFocused()) {
            topicField.setText(topic);
        }
    }

    @Override
    public void lagChanged(ServerConnection connection) {
        if (connection == current) {
            updateLag();
            updateNickButton();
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

    // ------------------------------------------------------------------ topic bar

    private void setupTopicBar() {
        topicField.setDisable(true);
        topicField.setOnAction(e -> channelState().ifPresent(channel -> runSafely(() -> channel.setTopic(topicField.getText()))));
        for (char mode : ChannelModeState.TOGGLES.toCharArray()) {
            ToggleButton button = new ToggleButton(String.valueOf(Character.toUpperCase(mode)));
            button.getStyleClass().add("mode-button");
            button.setFocusTraversable(false);
            button.setTooltip(new Tooltip(ChannelModeState.tooltip(mode)));
            button.setOnAction(e -> {
                toggleChannelMode(mode);
                refreshModes(); // shows the real state until the server confirms
            });
            modeToggles.put(mode, button);
            modeButtons.getChildren().add(button);
        }
        Button bans = modeButton('b', e -> {
            if (current != null && currentKey.isChannel()) {
                current.requestBanList(currentKey.getName());
            }
        });
        limitButton = modeButton('l', e -> askLimit());
        keyButton = modeButton('k', e -> onChannelKeyMenuItemClicked(null));
        modeButtons.getChildren().addAll(bans, limitButton, keyButton);
    }

    private Button modeButton(char mode, javafx.event.EventHandler<ActionEvent> action) {
        Button button = new Button(String.valueOf(Character.toUpperCase(mode)));
        button.getStyleClass().add("mode-button");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(ChannelModeState.tooltip(mode)));
        button.setOnAction(action);
        return button;
    }

    /** Mode buttons show the channel's real modes. */
    private void refreshModes() {
        Optional<Channel> channel = channelState();
        Set<Character> active = new HashSet<>();
        channel.ifPresent(c -> c.getModes().getAll().forEach(status -> active.add(status.getMode().getChar())));
        Map<Character, Boolean> state = ChannelModeState.from(active);
        modeToggles.forEach((mode, button) -> {
            button.setSelected(state.get(mode));
            button.setDisable(!channel.isPresent());
        });
        for (Button button : new Button[]{limitButton, keyButton}) {
            char mode = Character.toLowerCase(button.getText().charAt(0));
            button.getStyleClass().remove("active");
            if (state.get(mode)) {
                button.getStyleClass().add("active");
            }
        }
        modeButtons.getChildren().forEach(node -> node.setDisable(!channel.isPresent()));
    }

    // Asks for a user limit; empty removes it (-l)
    private void askLimit() {
        Optional<Channel> channel = channelState();
        if (!channel.isPresent()) {
            return;
        }
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Limit użytkowników");
        dialog.setHeaderText("Maksymalna liczba osób na kanale " + channel.get().getName() + " (puste usuwa limit)");
        Theme.apply(dialog.getDialogPane().getScene());
        dialog.showAndWait().ifPresent(value -> getClient().getServerInfo().getChannelMode('l').ifPresent(limitMode -> {
            String trimmed = value.trim();
            if (trimmed.isEmpty()) {
                channel.get().commands().mode().add(ModeStatus.Action.REMOVE, limitMode).execute();
            } else if (trimmed.matches("\\d{1,6}") && Integer.parseInt(trimmed) > 0) {
                channel.get().commands().mode().add(ModeStatus.Action.ADD, limitMode, trimmed).execute();
            } else {
                echo("Limit musi być dodatnią liczbą");
            }
        }));
    }

    // ------------------------------------------------------------------ user list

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
            usersHeader.setText(current == null ? "" : currentKey.isQuery() ? currentKey.getName() : current.getServer().getName());
            return;
        }
        List<PrefixUser> users = channel.get().getUsers().stream()
                .map(user -> new PrefixUser(user, prefixOf(channel.get(), user)))
                .sorted(Comparator.<PrefixUser>comparingInt(u -> Config.metaMap.getOrDefault(u.getPrefix(), 0)).reversed()
                        .thenComparing(u -> u.getUser().getNick(), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
        userList.setItems(FXCollections.observableArrayList(users));
        int ops = (int) users.stream().filter(u -> "~&@".indexOf(u.getPrefix()) >= 0).count();
        usersHeader.setText(PolishPlural.peopleHeader(users.size(), ops));
    }

    private static String prefixClass(char prefix) {
        switch (prefix) {
            case '@':
                return "op";
            case '%':
                return "halfop";
            case '+':
                return "voice";
            case '~':
            case '&':
                return "owner";
            default:
                return "none";
        }
    }

    private void setupUserPane() {
        userList.setCellFactory(view -> {
            ListCell<PrefixUser> cell = new ListCell<PrefixUser>() {
                @Override
                protected void updateItem(PrefixUser item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(null);
                    if (empty || item == null) {
                        setGraphic(null);
                        return;
                    }
                    Text prefix = new Text(String.valueOf(item.getPrefix()).trim());
                    prefix.getStyleClass().addAll("user-prefix", prefixClass(item.getPrefix()));
                    Text nick = new Text(item.getUser().getNick());
                    nick.getStyleClass().add("user-nick");
                    if (item.getUser().getNick().equalsIgnoreCase(ownNick())) {
                        nick.getStyleClass().add("own");
                    } else if (item.getUser().isAway()) {
                        nick.getStyleClass().add("away");
                    }
                    setGraphic(new TextFlow(prefix, nick));
                }
            };
            cell.setOnContextMenuRequested(e -> {
                if (cell.getItem() != null) {
                    userList.getSelectionModel().select(cell.getItem());
                    userContextMenu().show(cell, e.getScreenX(), e.getScreenY());
                }
            });
            return cell;
        });
        String[][] buttons = {{"Op", "DeOp"}, {"Ban", "Kick"}, {"Głos", "Whois"}, {"Prywatna", "Ignoruj"}};
        for (int row = 0; row < buttons.length; row++) {
            for (int col = 0; col < 2; col++) {
                String name = buttons[row][col];
                Button button = new Button(name);
                button.getStyleClass().add("user-button");
                button.setMaxWidth(Double.MAX_VALUE);
                button.setFocusTraversable(false);
                GridPane.setHgrow(button, Priority.ALWAYS);
                button.setOnAction(e -> userAction(name));
                userButtons.add(button, col, row);
            }
        }
    }

    private ContextMenu userContextMenu() {
        MenuItem privateMessage = new MenuItem("Prywatna wiadomość");
        privateMessage.setOnAction(e -> userAction("Prywatna"));
        MenuItem whoIs = new MenuItem("Informacje o użytkowniku");
        whoIs.setOnAction(e -> userAction("Whois"));
        MenuItem kick = new MenuItem("Wyrzuć");
        kick.setOnAction(e -> userAction("Kick"));
        MenuItem ban = new MenuItem("Zbanuj");
        ban.setOnAction(e -> userAction("Ban"));
        MenuItem op = new MenuItem("Nadaj uprawnienia operatora");
        op.setOnAction(e -> userAction("Op"));
        return new ContextMenu(privateMessage, whoIs, kick, ban, op);
    }

    // Buttons under the user list act on the selected user
    private void userAction(String action) {
        PrefixUser selected = userList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            echo("Wybierz użytkownika z listy");
            return;
        }
        User user = selected.getUser();
        String nick = user.getNick();
        switch (action) {
            case "Op":
                setUserMode(user, 'o', ModeStatus.Action.ADD);
                break;
            case "DeOp":
                setUserMode(user, 'o', ModeStatus.Action.REMOVE);
                break;
            case "Głos":
                setUserMode(user, 'v', ModeStatus.Action.ADD);
                break;
            case "Ban":
                channelState().ifPresent(channel -> runSafely(() -> {
                    irc().ban(channel.getName(), nick);
                    irc().kick(channel.getName(), nick, "");
                }));
                break;
            case "Kick":
                channelState().ifPresent(channel -> runSafely(() -> irc().kick(channel.getName(), nick, "")));
                break;
            case "Whois":
                runSafely(() -> irc().whois(nick));
                break;
            case "Prywatna":
                openQuery(nick);
                break;
            default:
                echo(ignoreList().add(nick) ? "Ignorujesz " + nick : nick + " jest już ignorowany");
                break;
        }
    }

    private void setUserMode(User user, char mode, ModeStatus.Action action) {
        channelState().ifPresent(channel -> {
            Optional<ChannelUserMode> userMode = getClient().getServerInfo().getChannelUserMode(mode);
            userMode.ifPresent(m -> runSafely(() -> channel.commands().mode().add(action, m, user).execute()));
        });
    }

    // ------------------------------------------------------------------ input row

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

    private void updateNickButton() {
        nickButton.setText(current == null ? "—" : current.ownNick());
    }

    @FXML
    private void onNickButtonClicked(ActionEvent event) {
        if (current == null) {
            echo("Brak połączenia z serwerem");
            return;
        }
        TextInputDialog dialog = new TextInputDialog(current.ownNick());
        dialog.setTitle("Zmień nick");
        dialog.setHeaderText("Nowy nick na serwerze " + current.getServer().getName());
        Theme.apply(dialog.getDialogPane().getScene());
        dialog.showAndWait().map(String::trim).filter(nick -> !nick.isEmpty()).ifPresent(nick -> {
            if (nick.chars().anyMatch(Character::isWhitespace)) {
                echo("Nick nie może zawierać spacji");
            } else {
                runSafely(() -> irc().setNick(nick));
            }
        });
    }

    private void updateLag() {
        long lag = current == null ? -1 : current.getLagMillis();
        lagLabel.setText(LagMeter.label(lag));
        lagBar.getStyleClass().removeAll("slow", "bad");
        if (lag < 0) {
            lagBar.setPrefWidth(0);
            lagBar.setMaxWidth(0);
            return;
        }
        LagMeter.Level level = LagMeter.level(lag);
        if (level == LagMeter.Level.SLOW) {
            lagBar.getStyleClass().add("slow");
        } else if (level == LagMeter.Level.BAD) {
            lagBar.getStyleClass().add("bad");
        }
        double width = Math.max(4, Math.min(40, lag * 40.0 / 1000));
        lagBar.setPrefWidth(width);
        lagBar.setMaxWidth(width);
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

    @FXML
    private void onChannelListMenuItemClicked(ActionEvent event) {
        if (runSafely(() -> irc().sendRaw("LIST"))) {
            show(ConversationKey.server()); // the reply is printed in the server buffer
        }
    }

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

    // Open colour preference window
    @FXML
    private void onPreferencesMenuItemClicked(ActionEvent event) throws IOException {
        new SceneFactory().openNewWindow("settings.fxml", "Preferencje");
    }

    // Exit the application
    @FXML
    private void onExitMenuItemClicked(ActionEvent event) {
        App.exit(); // App.stop() disconnects every server
    }

    // Channel key dialog (K button)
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
                    runSafely(() -> channel.commands().mode()
                            .add(isSet ? ModeStatus.Action.REMOVE : ModeStatus.Action.ADD, channelMode).execute()));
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
