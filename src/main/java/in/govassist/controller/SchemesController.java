package in.govassist.controller;

import in.govassist.model.Scheme;
import in.govassist.service.EligibilityService;
import in.govassist.view.SchemesView;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;

public final class SchemesController {
    public SchemesController(SchemesView view, EligibilityService eligibility) {
        FilteredList<Scheme> shown = new FilteredList<>(FXCollections.observableArrayList(eligibility.schemes()));
        view.list().setItems(shown);
        view.list().getSelectionModel().selectedItemProperty().addListener((o, a, scheme) -> view.show(scheme));
        view.search().textProperty().addListener((o, a, text) -> {
            String q = text.trim().toLowerCase(Locale.ROOT);
            shown.setPredicate(s -> q.isEmpty() || matches(s, q));
            if (view.list().getSelectionModel().isEmpty()) view.list().getSelectionModel().selectFirst();
        });
        view.list().getSelectionModel().selectFirst();
    }

    /** Matches the scheme's name or the plain wording of any of its rules. */
    private static boolean matches(Scheme s, String q) {
        return s.name().toLowerCase(Locale.ROOT).contains(q)
                || s.clauses().values().stream().anyMatch(c -> c.plain().toLowerCase(Locale.ROOT).contains(q));
    }
}
