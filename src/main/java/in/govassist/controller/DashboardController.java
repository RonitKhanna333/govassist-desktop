package in.govassist.controller;

import in.govassist.model.EvalResult;
import in.govassist.model.Profile;
import in.govassist.model.Scheme;
import in.govassist.model.Verdict;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.DashboardView;
import in.govassist.view.Dialogs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Recomputes the dashboard when the selected person, the people list or saved answers change. */
public final class DashboardController {
    private final DashboardView view;
    private final EligibilityService eligibility;
    private final ProfileService profiles;
    private final AppState state;

    public DashboardController(DashboardView view, EligibilityService eligibility, ProfileService profiles,
                               AppState state, Runnable openCheck) {
        this.view = view;
        this.eligibility = eligibility;
        this.profiles = profiles;
        this.state = state;
        view.startCheckButton().setOnAction(e -> openCheck.run());

        Map<String, Integer> rules = new LinkedHashMap<>();
        for (Scheme s : eligibility.schemes()) rules.put(s.slug(), s.clauses().size());
        view.setCoverage(rules);

        state.person.addListener((o, a, b) -> refresh());
        state.answersSaved.addListener((o, a, b) -> refresh());
        state.people.addListener((javafx.collections.ListChangeListener<Profile>) c -> refresh());
        refresh();
    }

    private void refresh() {
        Dialogs.guard(() -> {
            int rules = eligibility.schemes().stream().mapToInt(s -> s.clauses().size()).sum();
            Profile person = state.person.get();
            List<EvalResult> results = person == null ? List.of() : eligibility.checkAll(profiles.answers(person.id()));
            long eligible = results.stream().filter(r -> r.verdict() == Verdict.ELIGIBLE).count();
            view.setStats(eligibility.schemes().size(), rules, state.people.size(),
                    person == null ? "–" : String.valueOf(eligible),
                    person == null ? "pick a person" : "for " + person.name());
            view.setResults(person == null ? null : person.name(), results);

            List<DashboardView.PersonRow> rows = new ArrayList<>();
            for (Profile p : state.people) {
                long n = eligibility.checkAll(profiles.answers(p.id())).stream()
                        .filter(r -> r.verdict() == Verdict.ELIGIBLE).count();
                rows.add(new DashboardView.PersonRow(p.name(), p.relation() == null ? "household head" : p.relation(),
                        n + " eligible"));
            }
            view.setPeople(rows);
        });
    }
}
