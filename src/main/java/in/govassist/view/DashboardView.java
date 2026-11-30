package in.govassist.view;

import in.govassist.model.EvalResult;
import in.govassist.model.Verdict;
import java.util.List;
import java.util.Map;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Home page: headline numbers, three charts and two short lists. The controller fills it. */
public final class DashboardView extends ScrollPane {
    /** One row of the household list. */
    public record PersonRow(String name, String relation, String eligible) {}

    private final Label[] statValues = {new Label(), new Label(), new Label(), new Label()};
    private final Label[] statNotes = {new Label(), new Label(), new Label(), new Label()};
    private final PieChart pie = new PieChart();
    private final Label pieTitle = new Label();
    private final StackedBarChart<String, Number> progress = new StackedBarChart<>(new CategoryAxis(), new NumberAxis());
    private final BarChart<String, Number> coverage = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final VBox eligibleList = new VBox(2);
    private final VBox peopleList = new VBox(2);
    private final Button startCheck = new Button("Check eligibility");

    public DashboardView() {
        String[][] stats = {{"Schemes covered", Icons.SCHEMES, "stat-violet"},
                {"Official rules quoted", Icons.RULE, "stat-blue"},
                {"People saved", Icons.PEOPLE, "stat-amber"},
                {"Eligible schemes", Icons.CHECK, "stat-green"}};
        HBox statRow = new HBox(16);
        for (int i = 0; i < stats.length; i++) {
            Node icon = Icons.of(stats[i][1], 20, "stat-icon");
            StackPane badge = new StackPane(icon);
            badge.getStyleClass().addAll("stat-badge", stats[i][2]);
            statValues[i].getStyleClass().add("stat-value");
            statNotes[i].getStyleClass().add("stat-note");
            Label name = new Label(stats[i][0]);
            name.getStyleClass().add("stat-label");
            VBox text = new VBox(0, statValues[i], name, statNotes[i]);
            HBox card = new HBox(14, badge, text);
            card.setAlignment(Pos.CENTER_LEFT);
            card.getStyleClass().add("panel");
            card.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(card, Priority.ALWAYS);
            statRow.getChildren().add(card);
        }

        pie.setLegendSide(Side.BOTTOM);
        pie.setLabelsVisible(false);
        pie.setAnimated(false);
        pie.getStyleClass().add("verdict-pie");
        progress.setAnimated(false);
        progress.setLegendSide(Side.BOTTOM);
        progress.getStyleClass().add("condition-chart");
        coverage.setAnimated(false);
        coverage.setLegendVisible(false);
        coverage.getStyleClass().add("coverage-chart");
        pieTitle.getStyleClass().add("panel-title");
        GridPane charts = new GridPane();
        charts.setHgap(16);
        charts.add(panel(pieTitle, pie), 0, 0);
        charts.add(panel(title("Rules met per scheme"), progress), 1, 0);
        charts.add(panel(title("Official rules per scheme"), coverage), 2, 0);
        for (int i = 0; i < 3; i++) {
            javafx.scene.layout.ColumnConstraints c = new javafx.scene.layout.ColumnConstraints();
            c.setPercentWidth(i == 0 ? 30 : 35);
            charts.getColumnConstraints().add(c);
        }

        startCheck.getStyleClass().add("primary");
        HBox eligibleHead = new HBox(title("Schemes this person qualifies for"), spacer(), startCheck);
        eligibleHead.setAlignment(Pos.CENTER_LEFT);
        HBox lists = new HBox(16, panel(eligibleHead, eligibleList), panel(title("Household"), peopleList));
        lists.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        VBox content = new VBox(16, statRow, charts, lists);
        content.setPadding(new Insets(20));
        setContent(content);
        setFitToWidth(true);
        getStyleClass().add("plain-scroll");
    }

    public Button startCheckButton() { return startCheck; }

    public void setStats(int schemes, int rules, int people, String eligible, String eligibleNote) {
        statValues[0].setText(String.valueOf(schemes));
        statValues[1].setText(String.valueOf(rules));
        statValues[2].setText(String.valueOf(people));
        statValues[3].setText(eligible);
        statNotes[0].setText("from official documents");
        statNotes[1].setText("each with its exact quote");
        statNotes[2].setText("with their family");
        statNotes[3].setText(eligibleNote);
    }

    /** results is empty when no one is selected or nothing is answered yet. */
    public void setResults(String personName, List<EvalResult> results) {
        pieTitle.setText(personName == null ? "Verdicts (pick a person)" : "Verdicts for " + personName);
        int[] counts = new int[3];
        for (EvalResult r : results) counts[r.verdict().ordinal()]++;
        pie.setData(results.isEmpty() ? FXCollections.observableArrayList() : FXCollections.observableArrayList(
                new PieChart.Data("Eligible", counts[0]),
                new PieChart.Data("Not eligible", counts[1]),
                new PieChart.Data("Needs answers", counts[2])));

        XYChart.Series<String, Number> met = new XYChart.Series<>();
        XYChart.Series<String, Number> notMet = new XYChart.Series<>();
        XYChart.Series<String, Number> open = new XYChart.Series<>();
        met.setName("Met");
        notMet.setName("Not met");
        open.setName("Unanswered");
        for (EvalResult r : results) {
            met.getData().add(new XYChart.Data<>(r.scheme().slug(), r.met()));
            notMet.getData().add(new XYChart.Data<>(r.scheme().slug(), r.failed()));
            open.getData().add(new XYChart.Data<>(r.scheme().slug(), r.unknown()));
        }
        progress.getData().clear();
        if (!results.isEmpty()) {
            progress.getData().add(met);
            progress.getData().add(notMet);
            progress.getData().add(open);
        }

        eligibleList.getChildren().clear();
        results.stream().filter(r -> r.verdict() == Verdict.ELIGIBLE).forEach(r -> eligibleList.getChildren().add(
                row(r.scheme().name(), r.met() + " of " + r.results().size() + " rules met", "badge-ELIGIBLE", "Eligible")));
        if (eligibleList.getChildren().isEmpty()) {
            eligibleList.getChildren().add(muted(personName == null
                    ? "Pick a person in the sidebar card or on Check eligibility."
                    : "None yet. Answer more questions on Check eligibility."));
        }
    }

    public void setCoverage(Map<String, Integer> rulesPerScheme) {
        XYChart.Series<String, Number> s = new XYChart.Series<>();
        rulesPerScheme.forEach((slug, n) -> s.getData().add(new XYChart.Data<>(slug, n)));
        coverage.getData().setAll(List.of(s));
    }

    public void setPeople(List<PersonRow> people) {
        peopleList.getChildren().clear();
        for (PersonRow p : people) peopleList.getChildren().add(row(p.name(), p.relation(), "badge-plain", p.eligible()));
        if (people.isEmpty()) peopleList.getChildren().add(muted("No one saved yet. Add people on the Family page."));
    }

    private static HBox row(String title, String subtitle, String badgeClass, String badgeText) {
        Label t = new Label(title);
        t.getStyleClass().add("row-title");
        Label s = new Label(subtitle);
        s.getStyleClass().add("row-subtitle");
        Label badge = new Label(badgeText);
        badge.getStyleClass().addAll("badge", badgeClass);
        HBox row = new HBox(10, new VBox(1, t, s), spacer(), badge);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("list-row");
        return row;
    }

    private static VBox panel(Node header, Node body) {
        VBox p = new VBox(10, header, body);
        p.getStyleClass().add("panel");
        VBox.setVgrow(body, Priority.ALWAYS);
        if (body instanceof javafx.scene.chart.Chart chart) chart.setPrefHeight(270);
        return p;
    }

    private static Label title(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("panel-title");
        return l;
    }

    private static Label muted(String text) {
        Label l = ClauseCard.wrapped(text);
        l.getStyleClass().add("muted");
        return l;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
