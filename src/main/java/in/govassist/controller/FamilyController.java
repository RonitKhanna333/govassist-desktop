package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.service.ProfileService;
import in.govassist.view.Dialogs;
import in.govassist.view.FamilyView;

public final class FamilyController {
    private final FamilyView view;
    private final ProfileService profiles;
    private final AppState state;

    public FamilyController(FamilyView view, ProfileService profiles, AppState state) {
        this.view = view;
        this.profiles = profiles;
        this.state = state;
        view.addPersonButton().setOnAction(e -> Dialogs.askName("Add person", "Name")
                .ifPresent(name -> Dialogs.guard(() -> {
                    Profile p = profiles.create(name);
                    reload();
                    state.person.set(p);
                })));
        view.addMemberButton().setOnAction(e -> Dialogs.guard(this::addMember));
        view.deleteButton().setOnAction(e -> Dialogs.guard(this::delete));
        view.table().setOnMouseClicked(e -> {
            Profile p = view.table().getSelectionModel().getSelectedItem();
            if (p != null && e.getClickCount() == 2) state.person.set(p);   // double-click: make them the current person
        });
        reload();
    }

    public void reload() {
        state.people.setAll(profiles.list());
        if (state.person.get() != null && !state.people.contains(state.person.get())) state.person.set(null);
    }

    private void addMember() {
        Profile selected = selected("Select the household head to add a family member to.");
        if (selected.ownerId() != null) {
            throw new IllegalArgumentException("Select a household head (a person with no relation), not a family member.");
        }
        Dialogs.askMember(selected.name()).ifPresent(m -> Dialogs.guard(() -> {
            profiles.addFamilyMember(selected.id(), m[0], m[1]);
            reload();
        }));
    }

    private void delete() {
        Profile selected = selected("Select who to delete.");
        String extra = selected.ownerId() == null ? " This also removes their family members." : "";
        if (Dialogs.confirm("Delete " + selected.name() + " and their saved answers?" + extra)) {
            profiles.delete(selected.id());
            reload();
        }
    }

    private Profile selected(String hint) {
        Profile p = view.table().getSelectionModel().getSelectedItem();
        if (p == null) throw new IllegalArgumentException(hint);
        return p;
    }
}
