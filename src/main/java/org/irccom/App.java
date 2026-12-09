package org.irccom;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.irccom.helper.Theme;
import org.irccom.irc.Connect;

import java.io.IOException;

public class App extends Application {

    private static Scene scene;

    @Override
    public void start(Stage stage) throws IOException {
        setUserAgentStylesheet(Application.STYLESHEET_MODENA);
        scene = Theme.apply(new Scene(loadFXML("/fxml/menu"), 380,475 ));
        stage.setScene(scene);
        stage.show();
    }

    public static void setRoot(String fxml) throws IOException {
        scene.setRoot(loadFXML(fxml));

    }

    private static Parent loadFXML(String fxml) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource(fxml + ".fxml"));
        return fxmlLoader.load();
    }

    /** Closes the application: disconnects from IRC (see {@link #stop()}) and exits JavaFX. */
    public static void exit() {
        Platform.exit();
    }

    @Override
    public void stop() {
        if (Connect.client != null) {
            Connect.client.shutdown("Bye");
            Connect.client = null;
        }
        // make sure no IRC library thread keeps the JVM alive
        System.exit(0);
    }

    public static void main(String[] args) {
        launch();
    }

}