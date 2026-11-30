package in.govassist.view;

import in.govassist.model.Clause;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** One official clause: what it means in plain words, then the exact quote and its source. */
final class ClauseCard {
    private ClauseCard() {}

    static VBox of(Clause clause, Consumer<String> openUrl) {
        Label type = new Label(clause.type().toUpperCase());
        type.getStyleClass().addAll("pill", "pill-" + clause.type());
        Label plain = wrapped(clause.plain());
        Label quote = wrapped(clause.quote().replaceAll("\\s+", " ").trim());
        quote.getStyleClass().add("quote");
        VBox card = new VBox(6, type, plain, quote);
        card.getStyleClass().add("card");
        if (clause.sourceUrl() != null) {
            Hyperlink link = new Hyperlink("Official source" + (clause.page() != null ? " · page " + clause.page() : ""));
            link.setOnAction(e -> openUrl.accept(clause.sourceUrl()));
            card.getChildren().add(link);
        }
        return card;
    }

    /** The same clause can back several conditions; show it once. */
    static Collection<Clause> unique(List<Clause> clauses) {
        Map<String, Clause> byId = new LinkedHashMap<>();
        clauses.forEach(c -> byId.putIfAbsent(c.id(), c));
        return byId.values();
    }

    static Label wrapped(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        return label;
    }
}
