package in.govassist.view;

import in.govassist.model.AttributeSpec;
import in.govassist.model.CallRecord;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Request a phone interview for the current person, and see each call's transcript and saved answers. */
public final class CallView extends HBox {
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a");

    private final Label person = new Label();
    private final TextField phone = new TextField();
    private final javafx.scene.control.PasswordField password = new javafx.scene.control.PasswordField();
    private VBox passwordField;
    private final ToggleButton english = new ToggleButton("English");
    private final ToggleButton hindi = new ToggleButton("हिन्दी");
    private final Label questionsNote = new Label();
    private final VBox questionList = new VBox(4);
    private final CheckBox consent = new CheckBox("I agree to receive an automated call on this number.");
    private final Button call = new Button("Call me now");
    private final Label status = new Label();
    private final Button refresh = new Button("Refresh");
    private final ListView<CallRecord> history = new ListView<>();
    private final VBox detail = new VBox(10);
    private Map<String, AttributeSpec> specs = Map.of();

    public CallView(boolean available) {
        Label title = new Label("Request a call");
        title.getStyleClass().add("panel-title");
        Label intro = ClauseCard.wrapped("GovAssist calls and asks the eligibility questions. The answers are saved "
                + "for this person after the call. Calls go to the phone number of your GovAssist website account.");
        intro.getStyleClass().add("muted");
        person.getStyleClass().add("row-title");
        phone.setPromptText("10-digit mobile number");
        ToggleGroup lang = new ToggleGroup();
        english.setToggleGroup(lang);
        hindi.setToggleGroup(lang);
        english.getStyleClass().addAll("seg", "seg-first");
        hindi.getStyleClass().addAll("seg", "seg-last");
        hindi.setSelected(true);
        lang.selectedToggleProperty().addListener((o, a, b) -> { if (b == null) a.setSelected(true); });
        questionsNote.getStyleClass().add("heading");
        consent.setWrapText(true);
        call.getStyleClass().add("primary");
        call.setMaxWidth(Double.MAX_VALUE);
        call.disableProperty().bind(consent.selectedProperty().not());
        status.setWrapText(true);
        status.getStyleClass().add("muted");

        password.setPromptText("Password of your GovAssist website account");
        passwordField = field("GovAssist website password", password);
        passwordField.managedProperty().bind(passwordField.visibleProperty());
        VBox form = new VBox(12, title, intro, field("Person", person), field("Phone number", phone), passwordField,
                field("Language", new HBox(0, english, hindi)), questionsNote, questionList, consent, call, status);
        if (!available) {
            Label off = ClauseCard.wrapped("Calling is off: set GOVASSIST_API_URL (the GovAssist web API) or "
                    + "BLAND_API_KEY and restart the app.");
            off.getStyleClass().add("auth-error");
            form.getChildren().add(1, off);
            form.getChildren().forEach(n -> { if (n != off && n != title) n.setDisable(true); });
        }
        form.getStyleClass().add("panel");
        form.setPrefWidth(380);
        form.setMinWidth(340);
        ScrollPane formScroll = new ScrollPane(form);
        formScroll.setFitToWidth(true);
        formScroll.getStyleClass().add("plain-scroll");
        formScroll.setMinWidth(360);

        Label historyTitle = new Label("Call history");
        historyTitle.getStyleClass().add("panel-title");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox head = new HBox(historyTitle, gap, refresh);
        head.setAlignment(Pos.CENTER_LEFT);
        history.setPrefHeight(170);
        history.setPlaceholder(new Label("No calls yet"));
        history.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(CallRecord c, boolean empty) {
                super.updateItem(c, empty);
                setText(empty || c == null ? null : statusText(c.status()) + "  ·  " + c.phone() + "  ·  "
                        + (c.language().equals("hi") ? "Hindi" : "English")
                        + (c.createdAt() != null ? "  ·  " + WHEN.format(c.createdAt()) : ""));
            }
        });
        history.getSelectionModel().selectedItemProperty().addListener((o, a, c) -> showDetail(c));
        ScrollPane detailScroll = new ScrollPane(detail);
        detailScroll.setFitToWidth(true);
        detailScroll.getStyleClass().add("plain-scroll");
        VBox right = new VBox(12, head, history, detailScroll);
        right.getStyleClass().add("panel");
        VBox.setVgrow(detailScroll, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);

        setSpacing(16);
        setPadding(new Insets(20));
        getChildren().addAll(formScroll, right);
        showDetail(null);
    }

    public TextField phone() { return phone; }
    public javafx.scene.control.PasswordField password() { return password; }

    /** The password field shows only while the website account is not signed in. */
    public void setSignedIn(boolean signedIn) { passwordField.setVisible(!signedIn); }
    public Button callButton() { return call; }
    public Button refreshButton() { return refresh; }
    public CheckBox consent() { return consent; }
    public String language() { return hindi.isSelected() ? "hi" : "en"; }

    public void setSpecs(List<AttributeSpec> all) {
        specs = all.stream().collect(java.util.stream.Collectors.toMap(AttributeSpec::name, s -> s));
    }

    public void setPerson(String name, List<AttributeSpec> pending) {
        person.setText(name == null ? "No one selected — pick a person on Family or Check eligibility" : name);
        questionList.getChildren().clear();
        if (name == null) {
            questionsNote.setText("");
            return;
        }
        questionsNote.setText(pending.isEmpty() ? "Every question is already answered"
                : "The call will ask " + pending.size() + " question" + (pending.size() == 1 ? "" : "s"));
        for (AttributeSpec q : pending) {
            Label l = ClauseCard.wrapped("•  " + q.ask());
            l.getStyleClass().add("muted");
            questionList.getChildren().add(l);
        }
    }

    public void setHistory(List<CallRecord> calls) {
        history.getItems().setAll(calls);
        if (!calls.isEmpty()) history.getSelectionModel().selectFirst();
        else showDetail(null);
    }

    public void setStatus(String text) { status.setText(text == null ? "" : text); }

    private void showDetail(CallRecord c) {
        detail.getChildren().clear();
        if (c == null) {
            Label hint = ClauseCard.wrapped("Calls you request appear here. While a call is in progress the page checks "
                    + "every 20 seconds; press Refresh to check now.");
            hint.getStyleClass().add("muted");
            detail.getChildren().add(hint);
            return;
        }
        Label badge = new Label(statusText(c.status()));
        badge.getStyleClass().addAll("badge", switch (c.status()) {
            case "completed" -> "badge-ELIGIBLE";
            case "requested" -> "badge-plain";
            case "not_answered" -> "badge-INSUFFICIENT_INFO";
            default -> "badge-NOT_ELIGIBLE";
        });
        detail.getChildren().add(badge);
        if (!c.heard().isEmpty()) {
            detail.getChildren().add(heading("Answers heard on the call"));
            c.heard().forEach((attribute, words) -> {
                AttributeSpec q = specs.get(attribute);
                Label ask = ClauseCard.wrapped(q != null ? q.ask() : attribute);
                ask.getStyleClass().add("row-title");
                Object v = c.saved().get(attribute);
                Label said = ClauseCard.wrapped("Heard: “" + words + "”   →   "
                        + (v == null ? "not clear, so not saved" : "saved: " + display(v)));
                said.getStyleClass().add(v == null ? "muted" : "verdict-ELIGIBLE");
                VBox row = new VBox(2, ask, said);
                row.getStyleClass().add("list-row");
                detail.getChildren().add(row);
            });
        }
        if (!c.transcript().isEmpty()) {
            detail.getChildren().add(heading("Transcript"));
            for (String[] line : c.transcript()) {
                Label l = ClauseCard.wrapped((line[0].equals("user") ? "Caller: " : "Assistant: ") + line[1]);
                if (line[0].equals("user")) l.getStyleClass().add("row-title");
                detail.getChildren().add(l);
            }
        }
    }

    private static String statusText(String status) {
        return switch (status) {
            case "requested" -> "In progress";
            case "completed" -> "Completed";
            case "not_answered" -> "Not answered";
            default -> "Failed";
        };
    }

    private static String display(Object v) {
        if (Boolean.TRUE.equals(v)) return "Yes";
        if (Boolean.FALSE.equals(v)) return "No";
        if (v instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        if (AttributeSpec.OTHER.equals(v)) return "No";
        return String.valueOf(v);
    }

    private static VBox field(String label, javafx.scene.Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(6, l, input);
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("heading");
        return l;
    }
}
