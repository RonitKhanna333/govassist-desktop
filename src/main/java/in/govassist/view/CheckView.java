package in.govassist.view;

import in.govassist.model.AttributeSpec;
import in.govassist.model.EvalResult;
import in.govassist.model.Profile;
import in.govassist.model.Verdict;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Side;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Left: one question per attribute (Yes / No / Don't know). Right: a verdict
 * per scheme with the official clauses behind it, and two charts.
 * "Don't know" is left unanswered, which the engine treats as not-yet-asked.
 */
public final class CheckView extends BorderPane {
    private interface Input {
        Object value();
        void set(Object value);
    }

    private final ComboBox<Profile> person = new ComboBox<>();
    private final Button save = new Button("Save answers");
    private final Button check = new Button("Check eligibility");
    private final Button clear = new Button("Clear answers");
    private final Map<String, Input> inputs = new LinkedHashMap<>();
    private final Map<String, AttributeSpec> specs = new LinkedHashMap<>();
    private final TableView<EvalResult> table = new TableView<>();
    private final VBox detail = new VBox(10);
    private final PieChart pie = new PieChart();
    private final StackedBarChart<String, Number> bars =
            new StackedBarChart<>(new CategoryAxis(), new NumberAxis());
    private final Consumer<String> openUrl;

    public CheckView(List<AttributeSpec> questions, Consumer<String> openUrl) {
        this.openUrl = openUrl;
        questions.forEach(q -> specs.put(q.name(), q));

        person.setPromptText("Quick check (not saved)");
        person.setMinWidth(260);
        check.getStyleClass().add("primary");
        HBox top = new HBox(10, new Label("Person"), person, save, clear, spacer(), check);
        top.getStyleClass().add("toolbar");
        setTop(top);

        VBox form = new VBox(14);
        form.setPadding(new Insets(14));
        for (AttributeSpec q : questions) form.getChildren().add(question(q));
        ScrollPane formScroll = new ScrollPane(form);
        formScroll.setFitToWidth(true);
        formScroll.setMinWidth(380);

        buildTable();
        detail.setPadding(new Insets(14));
        ScrollPane detailScroll = new ScrollPane(detail);
        detailScroll.setFitToWidth(true);
        SplitPane results = new SplitPane(table, detailScroll);
        results.setOrientation(Orientation.VERTICAL);
        results.setDividerPositions(0.42);

        pie.setLegendSide(Side.BOTTOM);
        pie.setAnimated(false);
        pie.setLabelsVisible(false);   // the legend carries the counts; labels shrink the pie
        pie.setTitle("Schemes by verdict");
        pie.getStyleClass().add("verdict-pie");
        bars.setAnimated(false);
        bars.setTitle("Conditions per scheme");
        bars.setLegendSide(Side.BOTTOM);
        bars.getStyleClass().add("condition-chart");
        bars.getYAxis().setLabel("conditions");
        HBox charts = new HBox(10, pie, bars);
        HBox.setHgrow(pie, Priority.ALWAYS);
        HBox.setHgrow(bars, Priority.ALWAYS);
        charts.setPadding(new Insets(10));

        TabPane right = new TabPane(tab("Results", results), tab("Charts", charts));
        SplitPane main = new SplitPane(formScroll, right);
        main.setDividerPositions(0.36);
        setCenter(main);
        showResults(List.of());
    }

    // -- accessors for the controller ---------------------------------------

    public ComboBox<Profile> person() { return person; }
    public Button saveButton() { return save; }
    public Button checkButton() { return check; }
    public Button clearButton() { return clear; }

    /** Answers that are set; unanswered questions are absent. Throws IllegalArgumentException on text in a number box. */
    public Map<String, Object> answers() {
        Map<String, Object> out = new LinkedHashMap<>();
        inputs.forEach((name, input) -> {
            Object v = input.value();
            if (v != null) out.put(name, v);
        });
        return out;
    }

    public void setAnswers(Map<String, Object> answers) {
        inputs.forEach((name, input) -> input.set(answers.get(name)));
    }

    public void showResults(List<EvalResult> results) {
        table.setItems(FXCollections.observableArrayList(results));
        detail.getChildren().clear();
        if (results.isEmpty()) {
            detail.getChildren().add(placeholder("Answer what you can, then press “Check eligibility”. "
                    + "Questions left as “Don't know” are asked again, never counted as “no”."));
            pie.setData(FXCollections.observableArrayList());
            bars.getData().clear();
            return;
        }
        detail.getChildren().add(placeholder("Select a scheme to see why."));
        updateCharts(results);
        table.getSelectionModel().selectFirst();
    }

    // -- building ------------------------------------------------------------

    private VBox question(AttributeSpec q) {
        Label ask = ClauseCard.wrapped(q.ask());
        ask.getStyleClass().add("question");
        VBox box = new VBox(4, ask);
        if (q.help() != null) {
            Label help = ClauseCard.wrapped(q.help());
            help.getStyleClass().add("muted");
            box.getChildren().add(help);
        }
        Input input;
        if (q.kind() == AttributeSpec.Kind.NUMBER) {
            TextField field = new TextField();
            field.setPromptText(q.unit() != null ? q.unit() : "number");
            field.setMaxWidth(160);
            input = new Input() {
                @Override public Object value() {
                    String text = field.getText().trim();
                    if (text.isEmpty()) return null;
                    try {
                        return Double.valueOf(text);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("Enter a number for “" + q.label() + "”.");
                    }
                }
                @Override public void set(Object v) {
                    field.setText(v instanceof Number n ? stripZeros(n.doubleValue()) : "");
                }
            };
            box.getChildren().add(field);
        } else {
            ToggleGroup group = new ToggleGroup();
            RadioButton yes = new RadioButton("Yes");
            RadioButton no = new RadioButton("No");
            RadioButton unknown = new RadioButton("Don't know");
            yes.setToggleGroup(group);
            no.setToggleGroup(group);
            unknown.setToggleGroup(group);
            unknown.setSelected(true);
            boolean choice = q.kind() == AttributeSpec.Kind.CHOICE;
            input = new Input() {
                @Override public Object value() {
                    if (group.getSelectedToggle() == yes) return choice ? q.affirmativeIs() : Boolean.TRUE;
                    if (group.getSelectedToggle() == no) return choice ? AttributeSpec.OTHER : Boolean.FALSE;
                    return null;
                }
                @Override public void set(Object v) {
                    boolean affirmative = choice ? q.affirmativeIs().equals(v) : Boolean.TRUE.equals(v);
                    (v == null ? unknown : affirmative ? yes : no).setSelected(true);
                }
            };
            box.getChildren().add(new HBox(14, yes, no, unknown));
        }
        inputs.put(q.name(), input);
        return box;
    }

    private void buildTable() {
        TableColumn<EvalResult, String> name = new TableColumn<>("Scheme");
        name.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().scheme().name()));
        TableColumn<EvalResult, Verdict> verdict = new TableColumn<>("Verdict");
        verdict.setCellValueFactory(c -> new javafx.beans.property.ReadOnlyObjectWrapper<>(c.getValue().verdict()));
        verdict.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Verdict v, boolean empty) {
                super.updateItem(v, empty);
                getStyleClass().removeAll("verdict-ELIGIBLE", "verdict-NOT_ELIGIBLE", "verdict-INSUFFICIENT_INFO");
                setText(empty || v == null ? null : label(v));
                if (!empty && v != null) getStyleClass().add("verdict-" + v.name());
            }
        });
        TableColumn<EvalResult, String> met = new TableColumn<>("Rules met");
        met.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().met() + " of " + c.getValue().results().size()));
        TableColumn<EvalResult, String> needed = new TableColumn<>("Still unanswered");
        needed.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                String.valueOf(c.getValue().missingAttributes().size())));
        name.setPrefWidth(300);
        verdict.setPrefWidth(130);
        met.setPrefWidth(90);
        needed.setPrefWidth(110);
        table.getColumns().add(name);
        table.getColumns().add(verdict);
        table.getColumns().add(met);
        table.getColumns().add(needed);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("No results yet"));
        table.getSelectionModel().selectedItemProperty().addListener((o, a, r) -> { if (r != null) showDetail(r); });
    }

    private void showDetail(EvalResult r) {
        detail.getChildren().clear();
        Label title = new Label(r.scheme().name() + "  —  " + label(r.verdict()));
        title.getStyleClass().addAll("title", "verdict-" + r.verdict().name());
        title.setWrapText(true);
        detail.getChildren().add(title);

        if (r.verdict() == Verdict.NOT_ELIGIBLE) {
            detail.getChildren().add(heading("Why not: the rule you do not meet"));
            ClauseCard.unique(r.failedCitations()).forEach(c -> detail.getChildren().add(ClauseCard.of(c, openUrl)));
        } else if (!r.citations().isEmpty()) {
            detail.getChildren().add(heading(r.verdict() == Verdict.ELIGIBLE
                    ? "Because: the rules you meet" : "Settled so far"));
            ClauseCard.unique(r.citations()).forEach(c -> detail.getChildren().add(ClauseCard.of(c, openUrl)));
        }
        if (!r.missingAttributes().isEmpty()) {
            detail.getChildren().add(heading("Questions still needed"));
            for (String attribute : r.missingAttributes()) {
                AttributeSpec spec = specs.get(attribute);
                detail.getChildren().add(ClauseCard.wrapped("•  " + (spec != null ? spec.ask() : attribute)));
            }
        }
    }

    private void updateCharts(List<EvalResult> results) {
        int[] counts = new int[3];
        for (EvalResult r : results) counts[r.verdict().ordinal()]++;
        // Fixed order, zero slices kept: slice and legend colours are by index (app.css).
        pie.setData(FXCollections.observableArrayList(
                new PieChart.Data("Eligible (" + counts[0] + ")", counts[0]),
                new PieChart.Data("Not eligible (" + counts[1] + ")", counts[1]),
                new PieChart.Data("Needs more answers (" + counts[2] + ")", counts[2])));

        XYChart.Series<String, Number> met = new XYChart.Series<>();
        XYChart.Series<String, Number> notMet = new XYChart.Series<>();
        XYChart.Series<String, Number> unanswered = new XYChart.Series<>();
        met.setName("Met");
        notMet.setName("Not met");
        unanswered.setName("Unanswered");
        for (EvalResult r : results) {
            String scheme = r.scheme().slug();
            met.getData().add(new XYChart.Data<>(scheme, r.met()));
            notMet.getData().add(new XYChart.Data<>(scheme, r.failed()));
            unanswered.getData().add(new XYChart.Data<>(scheme, r.unknown()));
        }
        bars.getData().clear();
        bars.getData().add(met);
        bars.getData().add(notMet);
        bars.getData().add(unanswered);
    }

    static String label(Verdict v) {
        return switch (v) {
            case ELIGIBLE -> "Eligible";
            case NOT_ELIGIBLE -> "Not eligible";
            case INSUFFICIENT_INFO -> "Needs more answers";
        };
    }

    private static String stripZeros(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private static Tab tab(String title, javafx.scene.Node content) {
        Tab t = new Tab(title, content);
        t.setClosable(false);
        return t;
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("heading");
        return label;
    }

    private static Label placeholder(String text) {
        Label label = ClauseCard.wrapped(text);
        label.getStyleClass().add("muted");
        return label;
    }

    private static javafx.scene.layout.Region spacer() {
        javafx.scene.layout.Region r = new javafx.scene.layout.Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
