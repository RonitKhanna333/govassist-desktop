package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.CheckView;
import in.govassist.view.Dialogs;
import java.util.List;
import java.util.Map;

public final class CheckController {
    private final CheckView view;
    private final EligibilityService eligibility;
    private final ProfileService profiles;
    private final AppState state;

    public CheckController(CheckView view, EligibilityService eligibility, ProfileService profiles, AppState state) {
        this.view = view;
        this.eligibility = eligibility;
        this.profiles = profiles;
        this.state = state;
        view.person().setItems(state.people);
        view.person().valueProperty().bindBidirectional(state.person);
        state.person.addListener((o, a, p) -> Dialogs.guard(() -> {
            view.setAnswers(p == null ? Map.of() : profiles.answers(p.id()));
            if (p == null) view.showResults(List.of());
            else check();
        }));
        // Answers saved elsewhere (a phone call) show up here too.
        state.answersSaved.addListener((o, a, b) -> Dialogs.guard(() -> {
            Profile p = state.person.get();
            if (p != null) {
                view.setAnswers(profiles.answers(p.id()));
                check();
            }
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
        Profile person = state.person.get();
        if (person == null) throw new IllegalArgumentException("Choose a person first (or add one on the Family page).");
        profiles.saveAnswers(person.id(), view.answers());
        state.answersSaved.set(state.answersSaved.get() + 1);
        check();
    }
}
