package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.CheckView;
import in.govassist.view.Dialogs;
import java.util.List;
import java.util.Map;
import javafx.collections.ObservableList;

public final class CheckController {
    private final CheckView view;
    private final EligibilityService eligibility;
    private final ProfileService profiles;

    public CheckController(CheckView view, EligibilityService eligibility, ProfileService profiles,
                           ObservableList<Profile> people) {
        this.view = view;
        this.eligibility = eligibility;
        this.profiles = profiles;
        view.person().setItems(people);
        view.person().valueProperty().addListener((o, a, p) -> Dialogs.guard(() -> {
            view.setAnswers(p == null ? Map.of() : profiles.answers(p.id()));
            view.showResults(List.of());
        }));
        view.checkButton().setOnAction(e -> Dialogs.guard(this::check));
        view.saveButton().setOnAction(e -> Dialogs.guard(this::save));
        view.clearButton().setOnAction(e -> {
            view.setAnswers(Map.of());
            view.showResults(List.of());
        });
    }

    private void check() {
        Map<String, Object> answers = profiles.validate(view.answers());
        view.showResults(eligibility.checkAll(answers));
    }

    private void save() {
        Profile person = view.person().getValue();
        if (person == null) throw new IllegalArgumentException("Choose a person first (or add one on the Family tab).");
        profiles.saveAnswers(person.id(), view.answers());
        check();
    }
}
