package in.govassist;

import in.govassist.controller.MainController;
import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.DataAccessException;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.Dialogs;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {
    @Override public void start(Stage stage) {
        MainController main;
        try {
            JsonSchemeDao schemes = new JsonSchemeDao();
            ConnectionFactory connections = Db.fromEnvironment();
            Db.initSchema(connections);
            main = new MainController(new EligibilityService(schemes),
                    new ProfileService(new JdbcProfileDao(connections), schemes), getHostServices()::showDocument);
        } catch (DataAccessException e) {
            System.err.println("GovAssist cannot start: " + e.getMessage());
            Dialogs.error(e.getMessage() + "\n\nStart MySQL and set GOVASSIST_DB_URL, GOVASSIST_DB_USER and "
                    + "GOVASSIST_DB_PASSWORD if the defaults (localhost, root, no password) do not apply.");
            Platform.exit();
            return;
        }
        Scene scene = new Scene(main.view(), 1180, 760);
        scene.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
        stage.setTitle("GovAssist Desktop");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) { launch(args); }
}
