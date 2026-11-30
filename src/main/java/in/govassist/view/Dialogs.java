package in.govassist.view;

import in.govassist.dao.DataAccessException;
import in.govassist.service.ProfileService;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.GridPane;

/** Every modal the app shows, so controllers stay free of dialog code. */
public final class Dialogs {
    private Dialogs() {}

    public static void error(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    public static boolean confirm(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    /** Runs a user action; a rejected input or a database failure becomes a message, not a crash. */
    public static void guard(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | DataAccessException e) {
            error(e.getMessage());
        }
    }

    public static Optional<String> askName(String title, String prompt) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(prompt);
        return dialog.showAndWait();
    }

    /** name, relation */
    public static Optional<String[]> askMember(String household) {
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Add family member");
        dialog.setHeaderText("Add to " + household + "'s household");
        TextField name = new TextField();
        ChoiceBox<String> relation = new ChoiceBox<>();
        relation.getItems().addAll(ProfileService.RELATIONS);
        relation.setValue(ProfileService.RELATIONS.get(0));
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10));
        grid.addRow(0, new Label("Name"), name);
        grid.addRow(1, new Label("Relation"), relation);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(b -> b == ButtonType.OK ? new String[] {name.getText(), relation.getValue()} : null);
        return dialog.showAndWait();
    }
}
