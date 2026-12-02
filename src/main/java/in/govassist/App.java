package in.govassist;

import in.govassist.controller.AuthController;
import in.govassist.controller.MainController;
import in.govassist.dao.BlandVoiceClient;
import in.govassist.dao.CallDao;
import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.DataAccessException;
import in.govassist.dao.Db;
import in.govassist.dao.GroqLlmClient;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JdbcUserDao;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.model.User;
import in.govassist.service.AuthService;
import in.govassist.service.CallService;
import in.govassist.service.ChatService;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.AuthView;
import in.govassist.view.Dialogs;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class App extends Application {
    private Scene scene;
    private JsonSchemeDao schemes;
    private ConnectionFactory connections;
    private AuthService auth;
    private ChatService chat;

    @Override public void start(Stage stage) {
        try {
            schemes = new JsonSchemeDao();
            connections = Db.fromEnvironment();
            Db.initSchema(connections);
        } catch (DataAccessException e) {
            System.err.println("GovAssist cannot start: " + e.getMessage());
            Dialogs.error(e.getMessage() + "\n\nSet GOVASSIST_DB_URL, GOVASSIST_DB_USER and GOVASSIST_DB_PASSWORD "
                    + "to your Supabase Postgres connection (see README).");
            Platform.exit();
            return;
        }
        auth = new AuthService(new JdbcUserDao(connections));
        chat = chat(schemes);
        scene = new Scene(new StackPane(), 1280, 820);
        scene.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
        showSignIn();
        stage.setTitle("GovAssist");
        stage.setMinWidth(1000);
        stage.setMinHeight(660);
        stage.setScene(scene);
        stage.show();
    }

    private void showSignIn() {
        AuthView view = new AuthView(AuthService.MIN_PASSWORD);
        new AuthController(view, auth, this::showMain);
        scene.setRoot(view);
    }

    private void showMain(User user) {
        ProfileService profiles = new ProfileService(new JdbcProfileDao(connections), schemes, user.id());
        scene.setRoot(new MainController(user, new EligibilityService(schemes), profiles, chat, calls(profiles),
                getHostServices()::showDocument, this::showSignIn).view());
    }

    /** The deployed GovAssist web API; its calling backend is used unless BLAND_API_KEY is set. */
    private static final String WEB_API = "https://govassist-api-ronit-khannas-projects.vercel.app";

    /** Calls go through the GovAssist web API (it holds the Bland key), or straight to Bland with BLAND_API_KEY. */
    private CallService calls(ProfileService profiles) {
        String key = System.getenv("BLAND_API_KEY");
        if (key == null || key.isBlank()) {
            String api = System.getenv().getOrDefault("GOVASSIST_API_URL", WEB_API);
            if (api.isBlank()) return null;
            return new CallService(new in.govassist.dao.WebCallClient(api), new CallDao(connections), profiles, schemes, 4);
        }
        int minutes = 4;
        try {
            minutes = Math.max(1, Math.min(10, Integer.parseInt(System.getenv().getOrDefault("BLAND_MAX_MINUTES", "4"))));
        } catch (NumberFormatException ignored) {
            // keep the default
        }
        return new CallService(new BlandVoiceClient(key.trim(), System.getenv("BLAND_VOICE")), new CallDao(connections),
                profiles, schemes, minutes);
    }

    /** The chatbot is optional: without GROQ_API_KEY the Ask page explains how to turn it on. */
    private static ChatService chat(JsonSchemeDao schemes) {
        String key = System.getenv("GROQ_API_KEY");
        if (key == null || key.isBlank()) return null;
        String model = System.getenv().getOrDefault("GROQ_MODEL", "openai/gpt-oss-120b");
        return new ChatService(new GroqLlmClient(key.trim(), model), schemes);
    }

    public static void main(String[] args) { launch(args); }
}
