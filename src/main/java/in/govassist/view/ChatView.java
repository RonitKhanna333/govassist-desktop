package in.govassist.view;

import in.govassist.model.ChatReply;
import in.govassist.model.Clause;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A chat over every scheme's rules: each answer shows the clauses it came from. */
public final class ChatView extends BorderPane {
    public static final List<String> EXAMPLES = List.of(
            "Which schemes give a pension, and how much?",
            "What documents do I need for PM-KISAN?",
            "Who cannot get Ujjwala?",
            "Is there insurance for accidents?");

    private final VBox messages = new VBox(12);
    private final ScrollPane scroll = new ScrollPane(messages);
    private final TextField input = new TextField();
    private final Button send = new Button("Ask");
    private final FlowPane examples = new FlowPane(8, 8);
    private final HBox thinking;
    private final Consumer<String> openUrl;

    public ChatView(boolean available, Consumer<String> openUrl) {
        this.openUrl = openUrl;
        messages.setPadding(new Insets(16));
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("plain-scroll");
        messages.heightProperty().addListener((o, a, b) -> scroll.setVvalue(1.0));

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(18, 18);
        thinking = new HBox(8, spinner, new Label("Finding the rules…"));
        thinking.getStyleClass().add("muted");
        thinking.setAlignment(Pos.CENTER_LEFT);

        for (String example : EXAMPLES) {
            Button b = new Button(example);
            b.getStyleClass().add("chip");
            b.setOnAction(e -> { input.setText(example); send.fire(); });
            examples.getChildren().add(b);
        }
        Label intro = ClauseCard.wrapped("Ask anything about the schemes. Answers come only from the official rules, "
                + "and each one shows the rules it used. To find out if you qualify, use Check eligibility.");
        intro.getStyleClass().add("muted");
        messages.getChildren().addAll(intro, examples);

        input.setPromptText(available ? "Type your question…" : "Set GROQ_API_KEY to turn on the chat");
        HBox.setHgrow(input, Priority.ALWAYS);
        send.getStyleClass().add("primary");
        send.setDefaultButton(true);
        input.setDisable(!available);
        send.setDisable(!available);
        examples.setDisable(!available);
        HBox bar = new HBox(10, input, send);
        bar.getStyleClass().add("composer");

        setCenter(scroll);
        setBottom(bar);
    }

    public TextField input() { return input; }
    public Button sendButton() { return send; }

    public void addQuestion(String text) {
        Label bubble = ClauseCard.wrapped(text);
        bubble.getStyleClass().add("bubble-user");
        HBox row = new HBox(bubble);
        row.setAlignment(Pos.CENTER_RIGHT);
        messages.getChildren().add(row);
    }

    public void addReply(ChatReply reply) {
        Label text = ClauseCard.wrapped(reply.answer());
        VBox bubble = new VBox(8, text);
        bubble.getStyleClass().add(reply.grounded() ? "bubble-bot" : "bubble-unknown");
        if (!reply.citations().isEmpty()) {
            VBox cards = new VBox(8);
            for (Clause c : reply.citations()) cards.getChildren().add(ClauseCard.of(c, openUrl));
            TitledPane rules = new TitledPane("Rules used (" + reply.citations().size() + ")", cards);
            rules.setExpanded(false);
            bubble.getChildren().add(rules);
        }
        messages.getChildren().add(bubble);
    }

    public void addError(String message) {
        Label bubble = ClauseCard.wrapped(message);
        bubble.getStyleClass().add("bubble-error");
        messages.getChildren().add(bubble);
    }

    public void setBusy(boolean busy) {
        input.setDisable(busy);
        send.setDisable(busy);
        examples.setDisable(busy);
        messages.getChildren().remove(thinking);
        if (busy) messages.getChildren().add(thinking);
        else Platform.runLater(input::requestFocus);
    }
}
