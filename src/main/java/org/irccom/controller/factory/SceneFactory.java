package org.irccom.controller.factory;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.irccom.helper.Theme;

import java.io.IOException;

public class SceneFactory{

public void openNewWindow(String fxml, String title) throws IOException{
	FXMLLoader fxmlLoader = new FXMLLoader(getClass().getResource("/fxml/"+fxml));
	Parent root = fxmlLoader.load();
	Stage stage = new Stage();
	stage.setTitle(title);
	stage.initModality(Modality.NONE);
	stage.setScene(Theme.apply(new Scene(root)));
	stage.setMaxWidth(720);
	stage.setMaxHeight(480);
	stage.setMinWidth(380);
	stage.setMinHeight(360);
	stage.show();
	}
}
