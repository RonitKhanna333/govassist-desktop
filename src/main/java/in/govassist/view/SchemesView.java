package in.govassist.view;

import in.govassist.model.Clause;
import in.govassist.model.Condition;
import in.govassist.model.Scheme;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.VBox;

/** The knowledge base: every scheme, its rules, and the official clause behind each. */
public final class SchemesView extends SplitPane {
    private final ListView<Scheme> list = new ListView<>();
    private final VBox detail = new VBox(10);
    private final Consumer<String> openUrl;

    public SchemesView(Consumer<String> openUrl) {
        this.openUrl = openUrl;
        list.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Scheme item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
            }
        });
        list.setMinWidth(240);
        detail.setPadding(new Insets(16));
        ScrollPane scroll = new ScrollPane(detail);
        scroll.setFitToWidth(true);
        getItems().addAll(list, scroll);
        setDividerPositions(0.3);
    }

    public ListView<Scheme> list() { return list; }

    public void show(Scheme scheme) {
        detail.getChildren().clear();
        if (scheme == null) return;
        Label title = new Label(scheme.name());
        title.getStyleClass().add("title");
        title.setWrapText(true);
        detail.getChildren().add(title);
        if (scheme.authority() != null) detail.getChildren().add(muted(scheme.authority()));

        detail.getChildren().add(heading(scheme.decision().equals("ALL")
                ? "You qualify when ALL of these hold" : "You qualify when ANY of these holds"));
        for (Condition c : scheme.conditions()) {
            detail.getChildren().add(ClauseCard.wrapped("•  " + (c.asks() != null ? c.asks() : c.expr())));
        }

        detail.getChildren().add(heading("Official rules (" + scheme.clauses().size() + ")"));
        for (Clause clause : scheme.clauses().values()) detail.getChildren().add(ClauseCard.of(clause, openUrl));
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("heading");
        return label;
    }

    private static Label muted(String text) {
        Label label = ClauseCard.wrapped(text);
        label.getStyleClass().add("muted");
        return label;
    }
}
