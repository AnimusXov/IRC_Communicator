package org.irccom.controller.factory;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXDialog;
import com.jfoenix.controls.JFXDialogLayout;
import com.jfoenix.controls.events.JFXDialogEvent;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.collections.FXCollections;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.effect.BoxBlur;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.irccom.controller.MainWindowController;
import org.kitteh.irc.client.library.element.mode.ModeInfo;

import java.util.List;

public class JFXDialogFactory{
private final MainWindowController mainWindowController;

public JFXDialogFactory( MainWindowController mainWindowController ){ this.mainWindowController = mainWindowController; }

public void createJFXDialog( StackPane root, Node blurredNode, List<JFXButton> controls, String header, String body, int type ){
	
	TextField textField = new TextField();
	if ( type == 2 && mainWindowController.pointerCurrentChannel != null ) {
		mainWindowController.pointerCurrentChannel.getTopic().getValue().ifPresent(textField::setText);
	}
	BoxBlur blur = new BoxBlur(3, 3, 3);
	if ( controls.isEmpty() ) {
		controls.add(new JFXButton("Dodaj"));
	}
	JFXDialogLayout dialogLayout = new JFXDialogLayout();
	JFXDialog dialog = new JFXDialog(root, dialogLayout, JFXDialog.DialogTransition.TOP);
	
	controls.forEach(controlButton -> {
		controlButton.getStyleClass().add("confirm-button");
		controlButton.addEventHandler(MouseEvent.MOUSE_CLICKED, ( MouseEvent mouseEvent ) -> dialog.close());
	});
	dialogLayout.setHeading(new Label(header));
	dialogLayout.setBody(new Label(body));
	dialogLayout.setBody(textField);
	dialogLayout.setActions(controls);
	dialog.show();
	dialog.setOnDialogClosed(( JFXDialogEvent event1 ) -> {
		blurredNode.setEffect(null);
		
		Platform.runLater(() -> {
			switch ( type ) {
				case 1:
					// an empty name used to fall through to the topic branch
					String channel = textField.getText().trim();
					if ( !channel.isEmpty() && channel.chars().noneMatch(Character::isWhitespace) ) {
						mainWindowController.getClient().addChannel(channel);
					}
					break;
				case 2:
					if ( mainWindowController.pointerCurrentChannel != null ) {
						mainWindowController.pointerCurrentChannel.setTopic(textField.getText());
					}
					break;
				case 3:
					mainWindowController.setChannelKey(textField.getText().trim());
					break;
				default:
					break;
			}
			
		});
	});
	blurredNode.setEffect(blur);
	
}



// Shows a channel's ban list; selected entries can be removed (-b)
public void createBanListDialog( StackPane root, Node blurredNode, String channelName, List<ModeInfo> bans ){
	ListView<ModeInfo> list = new ListView<>(FXCollections.observableArrayList(bans));
	list.setPrefSize(420, 240);
	list.setPlaceholder(new Label("Brak zbanowanych użytkowników"));
	list.setCellFactory(view -> new ListCell<ModeInfo>(){
		@Override
		protected void updateItem( ModeInfo item, boolean empty ){
			super.updateItem(item, empty);
			setText(empty || item == null ? null
					: item.getMask().asString() + item.getCreator().map(creator -> "  (" + creator + ")").orElse(""));
		}
	});
	JFXButton unban = new JFXButton("Usuń bana");
	JFXButton close = new JFXButton("Zamknij");
	for ( JFXButton button : new JFXButton[]{unban, close} ) {
		button.setStyle("-fx-background-color: #29b6f6; -fx-text-fill: white;");
		button.getStyleClass().add("confirm-button");
	}
	JFXDialogLayout dialogLayout = new JFXDialogLayout();
	dialogLayout.setHeading(new Label("Lista zbanowanych użytkowników " + channelName));
	dialogLayout.setBody(list);
	dialogLayout.setActions(unban, close);
	JFXDialog dialog = new JFXDialog(root, dialogLayout, JFXDialog.DialogTransition.TOP);
	unban.setOnAction(event -> {
		ModeInfo selected = list.getSelectionModel().getSelectedItem();
		if ( selected != null ) {
			selected.remove();
			list.getItems().remove(selected);
		}
	});
	close.setOnAction(event -> dialog.close());
	dialog.setOnDialogClosed(event -> blurredNode.setEffect(null));
	blurredNode.setEffect(new BoxBlur(3, 3, 3));
	dialog.show();
}

public void createJFXRegisterDialog( StackPane root, Node blurredNode, List<JFXButton> controls,List<JFXButton> controls2, String header, String body, int type ){
	
	TextField email = new TextField();
	PasswordField password = new PasswordField();
	PasswordField passwordConfirmation = new PasswordField();
	Label validationError = new Label();
	TextField accountCodeConfirmation = new TextField();
	VBox vBox = new VBox();
	VBox vBox2 = new VBox();
	vBox.setSpacing(10);
	vBox2.setSpacing(10);
	
	email.setPromptText("Adres E-Mail");
	password.setPromptText("Hasło");
	passwordConfirmation.setPromptText("Potwierdź hasło");
	BoxBlur blur = new BoxBlur(3, 3, 3);
	if ( controls.isEmpty() ) {
		controls.add(new JFXButton("Zarejestruj"));
	}
	if ( controls2.isEmpty() ) {
		controls2.add(new JFXButton("Potwierdź"));
	}
	
	JFXDialogLayout dialogLayout = new JFXDialogLayout();
	JFXDialogLayout dialogLayout2 = new JFXDialogLayout();
	JFXDialog dialog = new JFXDialog(root, dialogLayout, JFXDialog.DialogTransition.TOP);
	JFXDialog dialog2 = new JFXDialog(root, dialogLayout2, JFXDialog.DialogTransition.TOP);
	controls.forEach(controlButton -> {
		controlButton.getStyleClass().add("confirm-button");
		controlButton.addEventHandler(MouseEvent.MOUSE_CLICKED, ( MouseEvent mouseEvent ) -> {
			String error = validateRegistration(email.getText(), password.getText(), passwordConfirmation.getText());
			if ( error != null ) {
				validationError.setText(error);
				return;
			}
			validationError.setText("");
			dialog2.show();
			dialog.close();
			String registerCommand = "REGISTER " + password.getText() + " " + email.getText().trim();
			Platform.runLater(() -> mainWindowController.getClient().sendMessage("NickServ", registerCommand));
		});
	});
	controls2.forEach(controlButton -> {
		controlButton.getStyleClass().add("confirm-button");
		controlButton.addEventHandler(MouseEvent.MOUSE_CLICKED, (MouseEvent mouseEvent) -> dialog2.close());
	});
	
	dialogLayout2.setHeading(new Label("Potwierdzenie adresu E-Mail"));
	dialogLayout.setHeading(new Label(header));
	vBox.getChildren().addAll(email,password,passwordConfirmation,validationError,new Label(body));
	vBox2.getChildren().addAll(accountCodeConfirmation, new Label("Wprowadź kod przesłany na adres E-Mail"));
	dialogLayout2.setBody(vBox2);
	dialogLayout2.setActions(controls2);
	dialogLayout.setBody(vBox);
	dialogLayout.setActions(controls);
	dialog.show();
	blurredNode.setEffect(blur);
	
	dialog2.setOnDialogClosed(( JFXDialogEvent event1 ) -> {
		blurredNode.setEffect(null);
		String code = accountCodeConfirmation.getText().trim();
		if ( !code.isEmpty() && !containsWhitespace(code) ) {
			Platform.runLater(() -> mainWindowController.getClient().sendMessage("NickServ", "CONFIRM " + code));
		}
	});
	
	dialog.setOnDialogClosed(( JFXDialogEvent event1 ) -> {
		if(!dialog2.isVisible()) {
			blurredNode.setEffect(null);
		}
	});
}

// Returns an error message, or null when the input can be sent to NickServ.
// Whitespace (including CR/LF) would split the REGISTER arguments or inject extra IRC lines.
private static String validateRegistration( String email, String password, String confirmation ){
	String trimmedEmail = email.trim();
	if ( trimmedEmail.isEmpty() || password.isEmpty() ) {
		return "Podaj adres E-Mail i hasło";
	}
	if ( containsWhitespace(trimmedEmail) || containsWhitespace(password) ) {
		return "Adres E-Mail i hasło nie mogą zawierać spacji";
	}
	if ( !password.equals(confirmation) ) {
		return "Hasła nie są takie same";
	}
	return null;
}

private static boolean containsWhitespace( String value ){
	return value.chars().anyMatch(Character::isWhitespace);
}
}
