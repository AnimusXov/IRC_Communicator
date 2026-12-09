package org.irccom.controller;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXListView;
import com.jfoenix.controls.JFXPasswordField;
import com.jfoenix.controls.JFXTextField;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.SelectionMode;
import javafx.scene.layout.StackPane;
import org.irccom.controller.custom.ChannelCellFactory;
import org.irccom.controller.factory.DialogWindowFactory;
import org.irccom.helper.Converter;
import org.irccom.passwords.Passwords;
import org.irccom.sqlite.model.Server;
import org.irccom.sqlite.model.User;
import org.irccom.sqlite.AuthMethod;
import org.irccom.sqlite.GenericDao;
import org.irccom.sqlite.ServerGenericDaoImpl;
import org.irccom.sqlite.UserGenericDaoImpl;


import java.util.Optional;

public class NewServerController   {

    static final String FALLBACK_EXPLANATION = "Systemowy magazyn haseł (Menedżer poświadczeń Windows, pęk kluczy macOS "
            + "lub Secret Service w Linuksie) jest niedostępny. Hasła nie są zapisywane na dysku: program pamięta je "
            + "tylko do zamknięcia i zapyta o hasło przy następnym połączeniu.";

    public JFXButton addNewChannelButton;
    Converter converter = new org.irccom.helper.Converter();

    public JFXTextField newServerName;
    public JFXTextField newServerIpAddress;
    public JFXTextField newServerPort;
    public JFXTextField newServerNickname;
    public JFXTextField newServerAlternativeNickname;
    public JFXTextField newServerRealName;
    public JFXTextField newServerUsername;
    public JFXPasswordField newServerPassword;
    public CheckBox newServerSecure;
    public CheckBox newServerClearPassword;
    public ChoiceBox<AuthMethod> newServerAuthMethod;
    public JFXListView<String> autoJoinChannelsListView;
    public JFXButton saveAutoJoinChannelsButton;

    private final GenericDao<User,Integer> USER_DAO = new UserGenericDaoImpl();
    private final ServerGenericDaoImpl SERVER_DAO = new ServerGenericDaoImpl();
    public JFXButton newUserAddButton;
    public StackPane stackPane;

    /** Server being edited, or null when adding a new one (set by the caller after loading). */
    private Server editedServer;
    // id of the server saved from this window (new server mode)
    private Optional<Integer> savedServerId = Optional.empty();

    private final ObservableSet<String> channelsSet = FXCollections.observableSet();

    @FXML
    private void handleNewServerSaveButtonAction(ActionEvent event) {
       saveNewSever(isEditing());
    }
    @FXML
    private void handleNewUserSaveButtonAction(ActionEvent event) {
        saveNewUser(isEditing());
    }
    @FXML
    private void handleNewChannelListButtonAction(ActionEvent event) {
        saveNewChannelList(isEditing());
    }

    // auto-join channels are stored in the user row, so this saves the user settings
    private void saveNewChannelList(boolean isUpdate){
        saveNewUser(isUpdate);
    }

    // id of the server this window edits: the selected one, or the one saved here
    private Optional<Integer> currentServerId(boolean isUpdate){
        if(isUpdate) {
            return Optional.of(editedServer.getId());
        }
        return savedServerId;
    }
    private void saveNewSever(boolean isUpdate){
        Server server = new Server(0,
                newServerName.getText(),
                newServerIpAddress.getText(),
                newServerPort.getText(),
                newServerSecure.isSelected()
        );
        if(server.getName().trim().isEmpty() || server.getIp().trim().isEmpty()) {
            DialogWindowFactory.showError("Błąd", "Podaj nazwę i adres serwera.");
            return;
        }
        Optional<Integer> id = currentServerId(isUpdate);
        id.ifPresent(server::setId);
        Optional<Server> conflict = SERVER_DAO.findConflict(server);
        if(conflict.isPresent()) {
            DialogWindowFactory.showError("Serwer już istnieje",
                    "Serwer \"" + conflict.get().getName() + "\" ma już taką nazwę lub ten sam adres i port.");
            return;
        }
        if(id.isPresent()) {
            // editing, or saving again from the same window: update instead of inserting
            SERVER_DAO.update(server);
        }
        else {
            savedServerId = SERVER_DAO.save(server);
        }

    }
    private void saveNewUser(boolean isUpdate){
        User user = new User();

        user.setNickname(newServerNickname.getText());
        user.setAlt_nickname(newServerAlternativeNickname.getText());
        user.setRealname(newServerRealName.getText());
        user.setUsername(newServerUsername.getText());
        // an empty field keeps the stored password; the checkbox removes it
        user.setPassword(newServerPassword.getText());
        user.setClearPassword(newServerClearPassword.isSelected());
        user.setAuthMethod(newServerAuthMethod.getValue());

        // read the list view directly so edited and removed channels are saved too
        if(!autoJoinChannelsListView.getItems().isEmpty()) {
            user.setChannels(String.join(",", autoJoinChannelsListView.getItems()));
        }
        channelsSet.clear();
        channelsSet.addAll(autoJoinChannelsListView.getItems());

        Optional<Integer> id = currentServerId(isUpdate);
        if(!id.isPresent()) {
            // the user row is keyed by server id, so the server has to be saved first
            DialogWindowFactory.showError("Błąd", "Najpierw zapisz serwer.");
            return;
        }
        int serverId = id.get();
        user.setId(serverId);
        Passwords passwords = Passwords.get();
        if(!newServerPassword.getText().isEmpty() && passwords.shouldExplainFallback()) {
            DialogWindowFactory.showInfo("Magazyn haseł niedostępny", FALLBACK_EXPLANATION);
        }
        try {
            if(USER_DAO.get(serverId).isPresent()) {
                USER_DAO.update(user);
            }
            else {
                USER_DAO.save(user);
            }
        } catch (IllegalStateException e) {
            DialogWindowFactory.showError("Błąd", e.getMessage());
            return;
        }
        showPasswordState(passwords.store().getPassword(serverId).isPresent());
    }

    /** Shows whether a password is stored, without putting it into the field. */
    private void showPasswordState(boolean stored){
        newServerPassword.clear();
        newServerPassword.setPromptText(stored ? "Hasło " + Passwords.get().storedHint() : "Hasło");
        newServerClearPassword.setSelected(false);
        newServerClearPassword.setVisible(stored);
        newServerClearPassword.setManaged(stored);
    }

    @FXML
    private void handleNewChannelButton(ActionEvent event)  {
        channelsSet.clear();
        channelsSet.addAll(autoJoinChannelsListView.getItems());
        channelsSet.add("#Nowy" + channelsSet.size());
        autoJoinChannelsListView.setItems(FXCollections.observableArrayList(channelsSet));
        autoJoinChannelsListView.refresh();
    }

    private void populateFields(){
        newServerName.setText(editedServer.getName());
        newServerIpAddress.setText(editedServer.getIp());
        newServerPort.setText(editedServer.getPort());
        newServerSecure.setSelected(editedServer.isSecure());
        Optional<User> user  = USER_DAO.get(editedServer.getId());
        user.ifPresent(value -> {
             newServerNickname.setText(value.getNickname());
             newServerAlternativeNickname.setText(value.getAlt_nickname());
             newServerRealName.setText(value.getRealname());
             newServerUsername.setText(value.getUsername());
             showPasswordState(value.getPassword() != null && !value.getPassword().isEmpty());
             newServerAuthMethod.setValue(value.getAuthMethod());
             if(value.getChannels()!=null) {
                 channelsSet.addAll(converter.stringToArray(value.getChannels()));
                 autoJoinChannelsListView.setItems(FXCollections.observableArrayList(channelsSet));
                 autoJoinChannelsListView.refresh();
             }

        });

    }


    @FXML
    public void initialize() {
    autoJoinChannelsListView.setEditable(true);
    autoJoinChannelsListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    autoJoinChannelsListView.setCellFactory(new ChannelCellFactory());
    autoJoinChannelsListView.setItems(FXCollections.observableArrayList(channelsSet));
    newServerAuthMethod.setItems(FXCollections.observableArrayList(AuthMethod.values()));
    newServerAuthMethod.setValue(AuthMethod.SERVER_PASSWORD);
    showPasswordState(false);



    }

    /** Called after the FXML is loaded: {@code server} is the server to edit, or null for a new one. */
    public void setEditedServer(Server server) {
        this.editedServer = server;
        if (server != null) {
            populateFields();
        }
    }

    private boolean isEditing() {
        return editedServer != null;
    }
}
