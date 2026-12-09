package org.irccom.controller.factory;

import javafx.scene.control.*;

import org.irccom.helper.Theme;

import java.util.Optional;

public class DialogWindowFactory {

    public static boolean showConfirmDialog(String title, String content) {
        ButtonType yes = new ButtonType("Potwierdź", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                content,
                yes,
                no);

        alert.setTitle(title);
        Theme.apply(alert.getDialogPane().getScene());
        Optional<ButtonType> result = alert.showAndWait();

        return result.orElse(no) == yes;
    }

    public static void showError(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR, content, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        Theme.apply(alert.getDialogPane().getScene());
        alert.showAndWait();
    }

    public static void showInfo(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, content, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        Theme.apply(alert.getDialogPane().getScene());
        alert.showAndWait();
    }

}
