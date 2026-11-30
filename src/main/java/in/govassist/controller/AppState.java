package in.govassist.controller;

import in.govassist.model.Profile;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** What every page shares: the saved people, who is selected, and a counter bumped when answers are saved. */
public final class AppState {
    public final ObservableList<Profile> people = FXCollections.observableArrayList();
    public final ObjectProperty<Profile> person = new SimpleObjectProperty<>();
    public final IntegerProperty answersSaved = new SimpleIntegerProperty();
}
