package in.govassist;

import in.govassist.controller.MainController;
import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.model.AttributeSpec;
import in.govassist.model.Profile;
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
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Renders each screen to a PNG so the layout can be looked at without
 * clicking through the app. Needs a display, so it only runs on request:
 * mvn test -Dtest=UiSnapshotTest -Dui.snapshot=target/ui
 */
@EnabledIfSystemProperty(named = "ui.snapshot", matches = ".+")
class UiSnapshotTest {
    @Test void renderScreens() throws Exception {
        File out = new File(System.getProperty("ui.snapshot"));
        out.mkdirs();

        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        ConnectionFactory cf = () -> DriverManager.getConnection(url);
        Db.initSchema(cf);
        JsonSchemeDao schemes = new JsonSchemeDao();
        EligibilityService eligibility = new EligibilityService(schemes);
        ProfileService profiles = new ProfileService(new JdbcProfileDao(cf), schemes);

        Profile ramesh = profiles.create("Ramesh");
        profiles.addFamilyMember(ramesh.id(), "Sita", "spouse");
        Map<String, Object> answers = new LinkedHashMap<>();
        for (AttributeSpec q : eligibility.questions()) {
            if (q.kind() == AttributeSpec.Kind.BOOLEAN) answers.put(q.name(), false);
        }
        answers.put("owns_cultivable_land", true);
        answers.put("age", 35.0);
        answers.remove("has_savings_bank_account");
        profiles.saveAnswers(ramesh.id(), answers);

        try { Platform.startup(() -> { }); } catch (IllegalStateException alreadyStarted) { /* reused toolkit */ }
        Parent[] root = new Parent[1];
        onFx(() -> {
            root[0] = new MainController(eligibility, profiles, u -> { }).view();
            Scene scene = new Scene(root[0], 1180, 760);
            scene.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
        Thread.sleep(600);

        snapshot(root[0], new File(out, "1-schemes.png"));

        onFx(() -> ((TabPane) root[0].lookup(".tab-pane")).getSelectionModel().select(2));
        Thread.sleep(400);
        snapshot(root[0], new File(out, "2-family.png"));

        onFx(() -> {
            ((TabPane) root[0].lookup(".tab-pane")).getSelectionModel().select(1);
            ComboBox<?> person = (ComboBox<?>) root[0].lookup(".combo-box");
            @SuppressWarnings("unchecked") ComboBox<Profile> combo = (ComboBox<Profile>) person;
            combo.getSelectionModel().select(0);
            root[0].lookupAll(".button").stream().map(n -> (Button) n)
                    .filter(b -> "Check eligibility".equals(b.getText())).findFirst().orElseThrow().fire();
        });
        Thread.sleep(800);
        snapshot(root[0], new File(out, "3-check.png"));

        onFx(() -> {
            TabPane right = (TabPane) root[0].lookupAll(".tab-pane").stream()
                    .filter(n -> n != root[0].lookup(".tab-pane")).findFirst().orElseThrow();
            right.getSelectionModel().select(1);
        });
        Thread.sleep(800);
        snapshot(root[0], new File(out, "4-charts.png"));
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
