package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.service.ProfileService;
import in.govassist.view.Dialogs;
import in.govassist.view.FamilyView;
import javafx.collections.ObservableList;

public final class FamilyController {
    private final FamilyView view;
    private final ProfileService profiles;
    private final ObservableList<Profile> people;

    public FamilyController(FamilyView view, ProfileService profiles, ObservableList<Profile> people) {
        this.view = view;
        this.profiles = profiles;
        this.people = people;
        view.addPersonButton().setOnAction(e -> Dialogs.askName("Add person", "Name")
                .ifPresent(name -> Dialogs.guard(() -> {
                    profiles.create(name);
                    reload();
                })));
        view.addMemberButton().setOnAction(e -> Dialogs.guard(this::addMember));
        view.deleteButton().setOnAction(e -> Dialogs.guard(this::delete));
        reload();
    }

    public void reload() {
        people.setAll(profiles.list());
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
