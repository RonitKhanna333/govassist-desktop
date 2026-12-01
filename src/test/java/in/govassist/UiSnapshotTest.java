package in.govassist;

import in.govassist.controller.MainController;
import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JdbcUserDao;
import in.govassist.model.User;
import in.govassist.service.AuthService;
import in.govassist.view.AuthView;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.model.AttributeSpec;
import in.govassist.model.Profile;
import in.govassist.service.ChatService;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import java.awt.image.BufferedImage;
import java.io.File;
import java.sql.DriverManager;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Labeled;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Renders each page to a PNG so the layout can be looked at without
 * clicking through the app. Needs a display, so it only runs on request:
 * mvn test -Dtest=UiSnapshotTest -Dui.snapshot=target/ui
 * The chat uses a canned model reply; no API key or network is needed.
 */
@EnabledIfSystemProperty(named = "ui.snapshot", matches = ".+")
class UiSnapshotTest {
    @Test void renderScreens() throws Exception {
        File out = new File(System.getProperty("ui.snapshot"));
        out.mkdirs();

        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        ConnectionFactory cf = () -> DriverManager.getConnection(url);
        Db.initSchema(cf);
        JsonSchemeDao schemes = new JsonSchemeDao();
        EligibilityService eligibility = new EligibilityService(schemes);
        User user = new AuthService(new JdbcUserDao(cf)).register("Ramesh Kumar", "ramesh@example.com", "a-long-password");
        ProfileService profiles = new ProfileService(new JdbcProfileDao(cf), schemes, user.id());
        ChatService chat = new ChatService((system, prompt) -> "{\"known\": true, \"answer\": \"Three schemes pay a "
                + "pension: Atal Pension Yojana (Rs. 1000 to 5000 a month after 60), the old-age pension under NSAP, and "
                + "PM-KMY for small farmers (Rs. 3000 a month after 60).\", \"used\": [\"apy/apy-pension-amount\", "
                + "\"pm-kmy/pmkmy-pension\"]}", schemes);

        CallServiceTest.FakeVoice voice = new CallServiceTest.FakeVoice();
        in.govassist.service.CallService calls = new in.govassist.service.CallService(voice,
                new in.govassist.dao.CallDao(cf), profiles, schemes, 4);
        Profile ramesh = profiles.create("Ramesh");
        profiles.addFamilyMember(ramesh.id(), "Sita", "spouse");
        Map<String, Object> answers = new LinkedHashMap<>();
        for (AttributeSpec q : eligibility.questions()) {
            if (q.kind() == AttributeSpec.Kind.BOOLEAN) answers.put(q.name(), false);
        }
        answers.put("owns_cultivable_land", true);
        answers.put("is_indian_citizen", true);
        answers.put("age", 35.0);
        answers.remove("has_savings_bank_account");
        profiles.saveAnswers(ramesh.id(), answers);

        try { Platform.startup(() -> { }); } catch (IllegalStateException alreadyStarted) { /* reused toolkit */ }
        Parent[] root = new Parent[1];
        Scene[] scene = new Scene[1];
        onFx(() -> {
            scene[0] = new Scene(new AuthView(AuthService.MIN_PASSWORD), 1320, 840);
            scene[0].getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene[0]);
            stage.show();
        });
        Thread.sleep(500);
        snapshot(scene[0].getRoot(), new File(out, "a-sign-in.png"));
        onFx(() -> ((AuthView) scene[0].getRoot()).setMode(true));
        Thread.sleep(300);
        snapshot(scene[0].getRoot(), new File(out, "b-sign-up.png"));

        onFx(() -> {
            root[0] = new MainController(user, eligibility, profiles, chat, calls, u -> { }, () -> { }).view();
            scene[0].setRoot(root[0]);
        });
        Thread.sleep(500);
        onFx(() -> {
            nav(root[0], "Check eligibility");
            @SuppressWarnings("unchecked") ComboBox<Profile> person = (ComboBox<Profile>) root[0].lookup(".combo-box");
            person.getSelectionModel().select(0);
            nav(root[0], "Dashboard");
        });
        Thread.sleep(900);
        snapshot(root[0], new File(out, "0-dashboard.png"));

        onFx(() -> nav(root[0], "Schemes"));
        Thread.sleep(500);
        snapshot(root[0], new File(out, "1-schemes.png"));

        onFx(() -> {
            nav(root[0], "Check eligibility");
            button(root[0], "Check eligibility", Button.class).fire();
        });
        Thread.sleep(900);
        snapshot(root[0], new File(out, "2-check.png"));

        onFx(() -> root[0].lookupAll(".tab-pane").stream().map(n -> (TabPane) n)
                .filter(TabPane::isVisible).filter(t -> t.getScene() != null).findFirst().orElseThrow()
                .getSelectionModel().select(1));
        Thread.sleep(900);
        snapshot(root[0], new File(out, "3-charts.png"));

        onFx(() -> {
            nav(root[0], "Ask");
            TextField input = (TextField) root[0].lookupAll(".text-field").stream()
                    .filter(n -> n.getScene() != null && n.isVisible() && ((TextField) n).getPromptText().startsWith("Type"))
                    .findFirst().orElseThrow();
            input.setText("Which schemes give a pension, and how much?");
            button(root[0], "Ask", Button.class).fire();
        });
        Thread.sleep(1200);
        snapshot(root[0], new File(out, "4-ask.png"));

        calls.placeCall(ramesh.id(), "Ramesh", "9599773843", "hi");
        voice.state = new in.govassist.dao.VoiceClient.CallState(true, true, "completed", java.util.List.of(
                new in.govassist.dao.VoiceClient.Line("assistant", "नमस्ते, मैं GovAssist से बात कर रहा हूँ। क्या अभी समय ठीक है?"),
                new in.govassist.dao.VoiceClient.Line("user", "हां सही है."),
                new in.govassist.dao.VoiceClient.Line("assistant", "क्या आपका किसी बैंक में बचत (सेविंग्स) खाता है?"),
                new in.govassist.dao.VoiceClient.Line("user", "हां,")));
        calls.sync(ramesh.id());
        onFx(() -> nav(root[0], "Phone call"));
        Thread.sleep(700);
        snapshot(root[0], new File(out, "6-call.png"));

        onFx(() -> nav(root[0], "Family"));
        Thread.sleep(500);
        snapshot(root[0], new File(out, "5-family.png"));
    }

    private static void nav(Parent root, String page) {
        button(root, page, javafx.scene.control.ToggleButton.class).fire();
    }

    /** The visible control of that type with that label (pages not shown are detached from the scene). */
    private static <T extends ButtonBase> T button(Parent root, String text, Class<T> type) {
        for (String selector : new String[] {".button", ".toggle-button"}) {
            for (Node n : root.lookupAll(selector)) {
                if (type.isInstance(n) && text.equals(((Labeled) n).getText()) && n.getScene() != null) return type.cast(n);
            }
        }
        throw new AssertionError("no " + type.getSimpleName() + " '" + text + "'");
    }

    private static void onFx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
    }

    private static void snapshot(Parent root, File file) throws Exception {
        WritableImage[] image = new WritableImage[1];
        onFx(() -> image[0] = root.getScene().snapshot(null));
        int w = (int) image[0].getWidth(), h = (int) image[0].getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image[0].getPixelReader().getArgb(x, y));
        ImageIO.write(png, "png", file);
    }
}
