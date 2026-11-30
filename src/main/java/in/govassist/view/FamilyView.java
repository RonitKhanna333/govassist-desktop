package in.govassist.view;

import in.govassist.model.Profile;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/** Household heads and their family members, stored in MySQL. */
public final class FamilyView extends BorderPane {
    private final TableView<Profile> table = new TableView<>();
    private final Button addPerson = new Button("Add person");
    private final Button addMember = new Button("Add family member");
    private final Button delete = new Button("Delete");

    public FamilyView(ObservableList<Profile> people) {
        TableColumn<Profile, String> name = new TableColumn<>("Name");
        name.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().name()));
        TableColumn<Profile, String> relation = new TableColumn<>("Relation");
        relation.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().relation() == null ? "household head" : c.getValue().relation()));
        TableColumn<Profile, String> household = new TableColumn<>("Household of");
        household.setCellValueFactory(c -> {
            Profile p = c.getValue();
            return new ReadOnlyStringWrapper(people.stream()
                    .filter(h -> h.id() == (p.ownerId() == null ? p.id() : p.ownerId()))
                    .map(Profile::name).findFirst().orElse(""));
        });
        table.getColumns().add(name);
        table.getColumns().add(relation);
        table.getColumns().add(household);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setItems(people);
        table.setPlaceholder(new Label("No one yet. Add a person to begin."));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label hint = new Label("Answers are saved per person on the Check eligibility tab.");
        hint.getStyleClass().add("muted");
        HBox bar = new HBox(10, addPerson, addMember, delete, spacer, hint);
        bar.getStyleClass().add("toolbar");
        addPerson.getStyleClass().add("primary");
        setTop(bar);
        setCenter(table);
        BorderPane.setMargin(table, new Insets(0));
    }

    public TableView<Profile> table() { return table; }
    public Button addPersonButton() { return addPerson; }
    public Button addMemberButton() { return addMember; }
    public Button deleteButton() { return delete; }
}
