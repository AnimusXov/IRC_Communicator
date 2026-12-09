package org.irccom.controller.factory;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXDialog;
import com.jfoenix.controls.JFXDialogLayout;
import com.jfoenix.controls.events.JFXDialogEvent;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.effect.BoxBlur;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.irccom.controller.MainWindowController;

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
				default:
					break;
			}
			
		});
	});
	blurredNode.setEffect(blur);
	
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
