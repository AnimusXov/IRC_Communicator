package org.irccom.controller;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXListView;
import com.jfoenix.controls.JFXTextField;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.CheckBox;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.irccom.App;
import org.irccom.controller.custom.ListViewComparator;
import org.irccom.controller.factory.DialogWindowFactory;
import org.irccom.helper.GlobalInstances;
import org.irccom.helper.Theme;
import org.irccom.irc.Connect;
import org.irccom.irc.LoginPolicy;
import org.irccom.passwords.Passwords;
import org.irccom.sqlite.AuthMethod;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.irccom.sqlite.GenericDao;
import org.irccom.sqlite.ServerGenericDaoImpl;
import org.irccom.sqlite.UserGenericDaoImpl;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

public class MenuController {

    public JFXButton editServer;
    public JFXTextField username;
    public JFXTextField alt_nickname;
    Connect conn = new Connect();
    public JFXButton addNewServerButton;
    public JFXButton connect;
    public JFXTextField nickname;
    public CheckBox useGlobalSettings;
    private boolean isSortedReversed = false;
    GlobalInstances helper = new GlobalInstances();

    private final GenericDao<Server,Integer> SERVER_DAO = new ServerGenericDaoImpl();
    private final GenericDao<User,Integer> USER_DAO = new UserGenericDaoImpl();

    @FXML
    ObservableList<Server> obsServerList = FXCollections.observableArrayList(SERVER_DAO.getAll());
    @FXML
    JFXListView<Server> serverList = new JFXListView<>();

    @FXML
    public void openNewWindow(String fxml, boolean isClose_stage, String title) throws IOException {
        Stage old_stage = (Stage) connect.getScene().getWindow();

        Scene scene;
        FXMLLoader fxmlLoader = new
        FXMLLoader(getClass().getResource("/fxml/"+fxml));
        Parent root1 = fxmlLoader.load();
        Stage stage = new Stage();
        stage.setTitle(title);
        stage.initModality(Modality.NONE);
        scene = Theme.apply(new Scene(root1));
        if(!isClose_stage) {
            stage.setScene(scene);
            stage.show();
            stage.setMaxWidth(380);
            stage.setMaxHeight(360);
            stage.setMinWidth(380);
            stage.setMinHeight(360);
            stage.getScene().getWindow().addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, this::closeWindowEvent);

        }
        else {
            old_stage.close();

            stage.setMinWidth(1200);
            stage.setMinHeight(800);

            stage.setScene(scene);
            stage.show();
	        stage.setOnCloseRequest(e -> Platform.exit());
        }
    }
    private void closeWindowEvent(WindowEvent event) {
    obsServerList.clear();
    obsServerList.addAll(SERVER_DAO.getAll());
    serverList.refresh();
    }



    // Action after connect button has been pressed
    @FXML
    private void handleConnectButtonAction(ActionEvent event) throws IOException {
        if(!serverList.getSelectionModel().isEmpty()) {
            Server server = serverList.getSelectionModel().getSelectedItem();
            Optional<User> savedUser = USER_DAO.get(server.getId());
            User user = savedUser.orElseGet(() -> new User(nickname.getText(), alt_nickname.getText(), username.getText()));
            if (savedUser.isPresent() && useGlobalSettings.isSelected()) {
                // "Użyj globalnych ustawień": the start screen's names win over the server's
                // saved ones; saved real name, password and channels are still used
                user.setNickname(nickname.getText());
                user.setAlt_nickname(alt_nickname.getText());
                user.setUsername(username.getText());
            }
            boolean useLogin = true;
            if (savedUser.isPresent() && user.getAuthMethod() != AuthMethod.NONE
                    && (user.getPassword() == null || user.getPassword().isEmpty())) {
                askSessionPassword(server, user);
            }
            if (savedUser.isPresent()) {
                LoginPolicy.Decision decision = LoginPolicy.decide(user.getAuthMethod(), server.isSecure(),
                        user.getPassword() != null && !user.getPassword().isEmpty());
                if (decision == LoginPolicy.Decision.CONFIRM_PLAINTEXT
                        && !DialogWindowFactory.showConfirmDialog("Połączenie bez szyfrowania",
                        "Połączenie z serwerem " + server.getName() + " nie używa TLS. Zapisane hasło zostanie "
                                + "wysłane jako zwykły tekst i może zostać przechwycone. Czy kontynuować?")) {
                    return;
                }
                if (decision == LoginPolicy.Decision.SASL_NEEDS_TLS) {
                    if (!DialogWindowFactory.showConfirmDialog("Logowanie SASL",
                            "Logowanie SASL jest dostępne tylko przez TLS. Czy połączyć bez logowania?")) {
                        return;
                    }
                    useLogin = false;
                }
            }
            conn.connect(server, user, savedUser.isPresent(), useLogin);
            openNewWindow("main_window.fxml", true, "JFFX");
        }
    }

    @FXML
    private void handleExitButtonAction(ActionEvent event) {
        App.exit();
    }

    @FXML
    private void handleNewServerButtonAction(ActionEvent event) throws IOException {
        helper.setPopulate(false);
        openNewWindow("new_server.fxml",false,"Dodawanie Nowego Servwera");
    }
    @FXML
    private void handleDeleteServerButtonAction(ActionEvent event) throws IOException {
        // If user chooses a confirm button, server will be deleted.
        if(serverList.getSelectionModel().isEmpty()) {
            return;
        }
        Server server = serverList.getSelectionModel().getSelectedItem();
        if(DialogWindowFactory.showConfirmDialog("Potwierdzenie usunięcia","Czy aby napewno usunąć "
                + server.getName() + "?")){
            // remove the saved user settings (incl. password) together with the server
            USER_DAO.get(server.getId()).ifPresent(USER_DAO::delete);
            SERVER_DAO.delete(server);
            serverList.getItems().remove(server);
            serverList.refresh();
        }

    }

    @FXML
    private void handleSortServerButtonAction(ActionEvent event) {
        if(!isSortedReversed){
        serverList.getItems().sort(new ListViewComparator().reversed());
        isSortedReversed = true;
        }
        else {
            serverList.getItems().sort(new ListViewComparator());
            isSortedReversed = false;
        }
    }

    @FXML
    private void handleEditServerButtonAction(ActionEvent event) throws IOException {
        if(!serverList.getSelectionModel().isEmpty()) {
            helper.setPopulate(true);
            helper.setServer(serverList.getSelectionModel().getSelectedItem());
            openNewWindow("new_server.fxml", false, "Edycja Informacji Użytkownika");
        }
    }


    // Without a keyring nothing is saved: ask for the password and keep it until the app closes
    private void askSessionPassword(Server server, User user) {
        Passwords passwords = Passwords.get();
        if (passwords.store().isPersistent()) {
            return;
        }
        if (passwords.shouldExplainFallback()) {
            DialogWindowFactory.showInfo("Magazyn haseł niedostępny", NewServerController.FALLBACK_EXPLANATION);
        }
        DialogWindowFactory.askPassword("Hasło", "Podaj hasło do logowania na serwerze " + server.getName())
                .ifPresent(password -> {
                    user.setPassword(password);
                    passwords.store().setPassword(server.getId(), password);
                });
    }

   @FXML
    public void initialize() throws SQLException {
        serverList.setItems(obsServerList);
        serverList.refresh();
        Platform.runLater(this::offerLegacyPasswordCleanup);
   }

    // Without a keyring, passwords saved by older versions stay in config.db until the user removes them
    private void offerLegacyPasswordCleanup() {
        Passwords passwords = Passwords.get();
        int count = passwords.legacyPlaintextCount();
        if (count > 0 && DialogWindowFactory.showConfirmDialog("Hasła zapisane jako tekst",
                "Systemowy magazyn haseł jest niedostępny, dlatego zapisane hasła (" + count + ") nadal są "
                        + "przechowywane jako zwykły tekst w pliku config.db. Czy usunąć je teraz? "
                        + "Jeśli je zostawisz, będą dalej używane przy łączeniu.")) {
            passwords.deleteLegacyPlaintext();
        }
    }
}
