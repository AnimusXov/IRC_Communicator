package org.irccom;

import javafx.application.Application;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.chat.IgnoreList;
import org.irccom.connection.ConnectionManager;
import org.irccom.connection.ServerConnection;
import org.irccom.controller.MainWindowController;
import org.irccom.helper.Theme;
import org.irccom.irc.Connect;
import org.irccom.logs.ChatLogWriter;
import org.irccom.logs.ChatLogger;
import org.irccom.logs.LogSettings;
import org.irccom.sqlite.ConfigLocation;
import org.irccom.sqlite.SettingsDao;
import org.irccom.sqlite.SqliteIgnoreStore;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;

/**
 * The JavaFX application. Holds the application-wide objects: the connection manager,
 * the single chat window and the start screen(s).
 */
public class App extends Application {

    private static final Logger logger = LogManager.getLogger(App.class);

    private static ConnectionManager connections;
    private static ChatLogger chatLogger;
    private static LogSettings logSettings;
    private static Stage mainStage;
    private static MainWindowController mainController;
    private static HostServices hostServices;

    @Override
    public void start(Stage stage) throws IOException {
        hostServices = getHostServices();
        setUserAgentStylesheet(Application.STYLESHEET_MODENA);
        stage.setScene(Theme.apply(new Scene(loadFXML("/fxml/menu"), 380, 475)));
        stage.setTitle("IRC Communicator");
        stage.show();
    }

    private static Parent loadFXML(String fxml) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource(fxml + ".fxml"));
        return fxmlLoader.load();
    }

    /** All open connections. */
    public static synchronized ConnectionManager connections() {
        if (connections == null) {
            SqliteIgnoreStore ignoreStore = new SqliteIgnoreStore();
            connections = new ConnectionManager(new Connect()::connect, Platform::runLater, chatLogger(),
                    serverId -> new IgnoreList(ignoreStore, serverId));
        }
        return connections;
    }

    /** Logging options (loaded from the settings table). */
    public static synchronized LogSettings logSettings() {
        if (logSettings == null) {
            SettingsDao settings = new SettingsDao();
            logSettings = new LogSettings(settings.getBoolean(LogSettings.ENABLED_KEY, true),
                    settings.getBoolean(LogSettings.SERVER_TAB_KEY, false));
        }
        return logSettings;
    }

    /** Chat logs in {@code <config folder>/logs}. */
    public static synchronized ChatLogger chatLogger() {
        if (chatLogger == null) {
            Path base;
            try {
                base = ConfigLocation.directory().resolve("logs");
            } catch (IOException e) {
                base = Paths.get(System.getProperty("user.home"), "irc-communicator-logs");
                logger.warn("Could not create the configuration folder, logging to {}", base);
            }
            chatLogger = new ChatLogger(base, logSettings(), new ChatLogWriter(), Clock.systemDefaultZone());
        }
        return chatLogger;
    }

    public static HostServices hostServices() {
        return hostServices;
    }

    /** Shows the chat window (creating it on first use) with the given connection selected. */
    public static void showMainWindow(ServerConnection focus) throws IOException {
        if (mainStage == null) {
            FXMLLoader loader = new FXMLLoader(App.class.getResource("/fxml/main_window.fxml"));
            Parent root = loader.load();
            mainController = loader.getController();
            mainStage = new Stage();
            mainStage.setTitle("IRC Communicator");
            mainStage.setMinWidth(1200);
            mainStage.setMinHeight(800);
            mainStage.setScene(Theme.apply(new Scene(root)));
            mainStage.setOnCloseRequest(e -> exit());
        }
        mainStage.show();
        mainStage.toFront();
        if (focus != null) {
            mainController.selectConnection(focus);
        }
    }

    /** Opens another start screen to connect to a further server. */
    public static void openStartScreen() throws IOException {
        Stage stage = new Stage();
        stage.setTitle("Połącz z serwerem");
        stage.setScene(Theme.apply(new Scene(loadFXML("/fxml/menu"), 380, 475)));
        stage.show();
    }

    /** Closes the application: disconnects every server (see {@link #stop()}) and exits JavaFX. */
    public static void exit() {
        Platform.exit();
    }

    @Override
    public void stop() {
        try {
            if (connections != null) {
                connections.shutdownAll("Bye");
            }
            if (chatLogger != null) {
                chatLogger.close();
            }
        } catch (RuntimeException e) {
            logger.warn("Error while disconnecting: {}", e.toString());
        }
        // make sure no IRC library thread keeps the JVM alive
        System.exit(0);
    }

    public static void main(String[] args) {
        launch();
    }
}
