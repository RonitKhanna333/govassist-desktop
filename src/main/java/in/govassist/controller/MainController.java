package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.CheckView;
import in.govassist.view.FamilyView;
import in.govassist.view.SchemesView;
import java.util.function.Consumer;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;

/** Wires the three screens to the services and shares one list of people between them. */
public final class MainController {
    private final BorderPane root = new BorderPane();

    public MainController(EligibilityService eligibility, ProfileService profiles, Consumer<String> openUrl) {
        ObservableList<Profile> people = FXCollections.observableArrayList();

        SchemesView schemes = new SchemesView(openUrl);
        CheckView check = new CheckView(eligibility.questions(), openUrl);
        FamilyView family = new FamilyView(people);
        new SchemesController(schemes, eligibility);
        new CheckController(check, eligibility, profiles, people);
        new FamilyController(family, profiles, people);

        TabPane tabs = new TabPane(tab("Schemes", schemes), tab("Check eligibility", check), tab("Family", family));
        Label header = new Label("GovAssist");
        header.getStyleClass().add("brand");
        Label footer = new Label("Guidance, not a government decision. Rules are quoted from official documents "
                + "but have not all been reviewed by a person yet.");
        footer.getStyleClass().add("footer");
        footer.setWrapText(true);
        root.setTop(header);
        root.setCenter(tabs);
        root.setBottom(footer);
        BorderPane.setMargin(header, new Insets(0));
    }

    public Parent view() { return root; }

    private static Tab tab(String title, javafx.scene.Node content) {
        Tab tab = new Tab(title, content);
        tab.setClosable(false);
        return tab;
    }
}
