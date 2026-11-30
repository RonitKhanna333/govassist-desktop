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
import javafx.scene.control.TextField;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The knowledge base: every scheme, its rules, and the official clause behind each. */
public final class SchemesView extends SplitPane {
    private final TextField search = new TextField();
    private final ListView<Scheme> list = new ListView<>();
    private final VBox detail = new VBox(10);
    private final Consumer<String> openUrl;

    public SchemesView(Consumer<String> openUrl) {
        this.openUrl = openUrl;
        search.setPromptText("Search schemes and rules…");
        list.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Scheme item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
                setWrapText(true);
                setPrefWidth(0);   // let the text wrap to the list width
            }
        });
        list.setPlaceholder(new Label("No scheme matches"));
        VBox left = new VBox(8, search, list);
        left.setPadding(new Insets(12));
        left.setMinWidth(260);
        VBox.setVgrow(list, Priority.ALWAYS);

        detail.setPadding(new Insets(18));
        ScrollPane scroll = new ScrollPane(detail);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("plain-scroll");
        getItems().addAll(left, scroll);
        setDividerPositions(0.3);
    }

    public TextField search() { return search; }

    public ListView<Scheme> list() { return list; }

    public void show(Scheme scheme) {
        detail.getChildren().clear();
        if (scheme == null) return;
        Label title = new Label(scheme.name());
        title.getStyleClass().add("detail-title");
        title.setWrapText(true);
        detail.getChildren().add(title);
        if (scheme.authority() != null) {
            Label authority = ClauseCard.wrapped(scheme.authority());
            authority.getStyleClass().add("muted");
            detail.getChildren().add(authority);
        }

        // These are the questions, not the requirements: an exclusion reads "Are you a tax payer?"
        detail.getChildren().add(heading("Questions that decide it (" + scheme.conditions().size() + ")"));
        VBox conditions = new VBox(6);
        conditions.getStyleClass().add("card");
        for (Condition c : scheme.conditions()) {
            conditions.getChildren().add(ClauseCard.wrapped("•  " + (c.asks() != null ? c.asks() : c.expr())));
        }
        detail.getChildren().add(conditions);

        detail.getChildren().add(heading("Official rules (" + scheme.clauses().size() + ")"));
        for (Clause clause : scheme.clauses().values()) detail.getChildren().add(ClauseCard.of(clause, openUrl));
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("heading");
        return label;
    }
}
