package in.govassist.view;

import in.govassist.model.AttributeSpec;
import in.govassist.model.EvalResult;
import in.govassist.model.Profile;
import in.govassist.model.Verdict;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

/**
 * Left: one question per attribute (Yes / No / Don't know). Right: summary
 * tiles, a board with one column per verdict and a card per scheme, the
 * official clauses behind the selected card, and two charts. "Don't know"
 * is left unanswered, which the engine treats as not-yet-asked, never "no".
 */
public final class CheckView extends BorderPane {
    private interface Input {
        Object value();
        void set(Object value);
    }

    /** Board order, left to right. */
    private static final Verdict[] COLUMNS = {Verdict.ELIGIBLE, Verdict.INSUFFICIENT_INFO, Verdict.NOT_ELIGIBLE};

    private final ComboBox<Profile> person = new ComboBox<>();
    private final Button save = new Button("Save answers");
    private final Button check = new Button("Check eligibility");
    private final Button clear = new Button("Clear");
    private final Label answered = new Label();
    private final Map<String, Input> inputs = new LinkedHashMap<>();
    private final Map<String, AttributeSpec> specs = new LinkedHashMap<>();
    private final Map<Verdict, Label> tileCounts = new LinkedHashMap<>();
    private final Map<Verdict, VBox> columnCards = new LinkedHashMap<>();
    private final Map<Verdict, Label> columnCounts = new LinkedHashMap<>();
    private final VBox detail = new VBox(10);
    private final PieChart pie = new PieChart();
    private final StackedBarChart<String, Number> bars = new StackedBarChart<>(new CategoryAxis(), new NumberAxis());
    private final Consumer<String> openUrl;
    private Node selectedCard;

    public CheckView(List<AttributeSpec> questions, Consumer<String> openUrl) {
        this.openUrl = openUrl;
        questions.forEach(q -> specs.put(q.name(), q));

        person.setPromptText("Quick check (not saved)");
        person.setMinWidth(220);
        check.getStyleClass().add("primary");
        answered.getStyleClass().add("muted");
        HBox top = new HBox(10, new Label("Person"), person, save, clear, answered, spacer(), check);
        top.getStyleClass().add("toolbar");
        top.setAlignment(Pos.CENTER_LEFT);
        setTop(top);

        VBox form = new VBox(10);
        form.setPadding(new Insets(16));
        Label formTitle = new Label("Your answers");
        formTitle.getStyleClass().add("panel-title");
        form.getChildren().add(formTitle);
        for (AttributeSpec q : questions) form.getChildren().add(question(q));
        ScrollPane formScroll = scroll(form);
        formScroll.setMinWidth(360);

        HBox tiles = new HBox(12);
        for (Verdict v : COLUMNS) {
            Label count = new Label("–");
            count.getStyleClass().add("tile-count");
            Label caption = new Label(label(v));
            caption.getStyleClass().add("tile-caption");
            VBox tile = new VBox(0, count, caption);
            tile.getStyleClass().addAll("tile", "tile-" + v.name());
            tile.setMaxWidth(Double.MAX_VALUE);
            tile.setMinHeight(Region.USE_PREF_SIZE);
            HBox.setHgrow(tile, Priority.ALWAYS);
            tiles.getChildren().add(tile);
            tileCounts.put(v, count);
        }
        tiles.setMinHeight(Region.USE_PREF_SIZE);

        HBox board = new HBox(12);
        for (Verdict v : COLUMNS) {
            Circle dot = new Circle(4);
            dot.getStyleClass().add("dot-" + v.name());
            Label name = new Label(v == Verdict.INSUFFICIENT_INFO ? "Needs answers" : label(v));
            name.getStyleClass().add("column-title");
            Label count = new Label("0");
            count.getStyleClass().add("column-count");
            HBox head = new HBox(8, dot, name, count);
            head.setAlignment(Pos.CENTER_LEFT);
            VBox cards = new VBox(8);
            VBox column = new VBox(10, head, cards);
            column.getStyleClass().add("board-column");
            column.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(column, Priority.ALWAYS);
            board.getChildren().add(column);
            columnCards.put(v, cards);
            columnCounts.put(v, count);
        }
        ScrollPane boardScroll = scroll(board);

        detail.setPadding(new Insets(16));
        SplitPane results = new SplitPane(boardScroll, scroll(detail));
        results.setOrientation(Orientation.VERTICAL);
        results.setDividerPositions(0.5);

        pie.setLegendSide(Side.BOTTOM);
        pie.setAnimated(false);
        pie.setLabelsVisible(false);   // the legend carries the counts; labels shrink the pie
        pie.setTitle("Schemes by verdict");
        pie.getStyleClass().add("verdict-pie");
        bars.setAnimated(false);
        bars.setTitle("Rules per scheme");
        bars.setLegendSide(Side.BOTTOM);
        bars.getStyleClass().add("condition-chart");
        HBox charts = new HBox(12, pie, bars);
        HBox.setHgrow(pie, Priority.ALWAYS);
        HBox.setHgrow(bars, Priority.ALWAYS);
        charts.setPadding(new Insets(12));

        TabPane tabs = new TabPane(tab("Board", results), tab("Charts", charts));
        VBox right = new VBox(12, tiles, tabs);
        right.setPadding(new Insets(16, 16, 0, 16));
        VBox.setVgrow(tabs, Priority.ALWAYS);
        SplitPane main = new SplitPane(formScroll, right);
        main.setDividerPositions(0.31);
        setCenter(main);
        showResults(List.of());
        updateAnswered();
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
        updateAnswered();
    }

    public void showResults(List<EvalResult> results) {
        detail.getChildren().clear();
        selectedCard = null;
        for (Verdict v : COLUMNS) {
            List<EvalResult> inColumn = results.stream().filter(r -> r.verdict() == v).toList();
            tileCounts.get(v).setText(results.isEmpty() ? "–" : String.valueOf(inColumn.size()));
            columnCounts.get(v).setText(String.valueOf(inColumn.size()));
            VBox cards = columnCards.get(v);
            cards.getChildren().clear();
            for (EvalResult r : inColumn) cards.getChildren().add(card(r));
        }
        if (results.isEmpty()) {
            detail.getChildren().add(muted("Answer what you can, then press “Check eligibility”. "
                    + "Questions left as “Don't know” are asked again, never counted as “no”."));
            pie.setData(FXCollections.observableArrayList());
            bars.getData().clear();
            return;
        }
        detail.getChildren().add(muted("Click a scheme card to see the exact rules behind its verdict."));
        updateCharts(results);
        for (Verdict v : COLUMNS) {
            if (!columnCards.get(v).getChildren().isEmpty()) {
                select(columnCards.get(v).getChildren().get(0), results.stream().filter(r -> r.verdict() == v).findFirst().orElseThrow());
                break;
            }
        }
    }

    // -- building ------------------------------------------------------------

    private Node card(EvalResult r) {
        Label name = ClauseCard.wrapped(r.scheme().name());
        name.getStyleClass().add("card-title");
        int total = r.results().size();
        ProgressBar bar = new ProgressBar(total == 0 ? 0 : (double) r.met() / total);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("bar-" + r.verdict().name());
        Label met = new Label(r.met() + " of " + total + " rules met");
        met.getStyleClass().add("muted");
        javafx.scene.layout.FlowPane meta = new javafx.scene.layout.FlowPane(8, 4, met);
        meta.setAlignment(Pos.CENTER_LEFT);
        if (!r.missingAttributes().isEmpty()) {
            Label open = new Label(r.missingAttributes().size() + " to answer");
            open.getStyleClass().addAll("badge", "badge-INSUFFICIENT_INFO");
            meta.getChildren().add(open);
        }
        VBox card = new VBox(8, name, bar, meta);
        card.getStyleClass().add("scheme-card");
        card.setOnMouseClicked(e -> select(card, r));
        return card;
    }

    private void select(Node card, EvalResult r) {
        if (selectedCard != null) selectedCard.getStyleClass().remove("selected");
        card.getStyleClass().add("selected");
        selectedCard = card;
        showDetail(r);
    }

    private VBox question(AttributeSpec q) {
        Label ask = ClauseCard.wrapped(q.ask());
        ask.getStyleClass().add("question");
        VBox box = new VBox(6, ask);
        box.getStyleClass().add("question-card");
        if (q.help() != null) box.getChildren().add(muted(q.help()));
        Input input;
        if (q.kind() == AttributeSpec.Kind.NUMBER) {
            TextField field = new TextField();
            field.setPromptText(q.unit() != null ? q.unit() : "number");
            field.setMaxWidth(160);
            field.textProperty().addListener((o, a, b) -> updateAnswered());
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
            ToggleButton yes = segment("Yes", group, "seg-first");
            ToggleButton no = segment("No", group, "seg-mid");
            ToggleButton unknown = segment("Don't know", group, "seg-last");
            unknown.setSelected(true);
            group.selectedToggleProperty().addListener((o, a, b) -> {
                if (b == null) a.setSelected(true);   // a segmented control always has one choice
                updateAnswered();
            });
            boolean choice = q.kind() == AttributeSpec.Kind.CHOICE;
            input = new Input() {
                @Override public Object value() {
                    if (yes.isSelected()) return choice ? q.affirmativeIs() : Boolean.TRUE;
                    if (no.isSelected()) return choice ? AttributeSpec.OTHER : Boolean.FALSE;
                    return null;
                }
                @Override public void set(Object v) {
                    boolean affirmative = choice ? q.affirmativeIs().equals(v) : Boolean.TRUE.equals(v);
                    (v == null ? unknown : affirmative ? yes : no).setSelected(true);
                }
            };
            box.getChildren().add(new HBox(0, yes, no, unknown));
        }
        inputs.put(q.name(), input);
        return box;
    }

    private static ToggleButton segment(String text, ToggleGroup group, String position) {
        ToggleButton b = new ToggleButton(text);
        b.setToggleGroup(group);
        b.getStyleClass().addAll("seg", position);
        return b;
    }

    private void updateAnswered() {
        long n = inputs.values().stream().filter(i -> {
            try {
                return i.value() != null;
            } catch (IllegalArgumentException e) {
                return true;   // typed, just not a number yet
            }
        }).count();
        answered.setText(n + " of " + inputs.size() + " answered");
    }

    private void showDetail(EvalResult r) {
        detail.getChildren().clear();
        Label title = ClauseCard.wrapped(r.scheme().name());
        title.getStyleClass().add("detail-title");
        Label badge = new Label(label(r.verdict()));
        badge.getStyleClass().addAll("badge", "badge-" + r.verdict().name());
        detail.getChildren().addAll(title, badge);

        if (r.verdict() == Verdict.NOT_ELIGIBLE) {
            detail.getChildren().add(heading("Why not: the rule you do not meet"));
            ClauseCard.unique(r.failedCitations()).forEach(c -> detail.getChildren().add(ClauseCard.of(c, openUrl)));
        } else if (!r.citations().isEmpty()) {
            detail.getChildren().add(heading(r.verdict() == Verdict.ELIGIBLE ? "Because: the rules you meet" : "Settled so far"));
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

    private static ScrollPane scroll(Node content) {
        ScrollPane s = new ScrollPane(content);
        s.setFitToWidth(true);
        s.getStyleClass().add("plain-scroll");
        return s;
    }

    private static Tab tab(String title, Node content) {
        Tab t = new Tab(title, content);
        t.setClosable(false);
        return t;
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("heading");
        return label;
    }

    private static Label muted(String text) {
        Label label = ClauseCard.wrapped(text);
        label.getStyleClass().add("muted");
        return label;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
