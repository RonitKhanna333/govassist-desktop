package in.govassist.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Sign in or create an account. One form; the switch link toggles the extra sign-up fields. */
public final class AuthView extends HBox {
    private final Label heading = new Label();
    private final Label subheading = new Label();
    private final TextField name = new TextField();
    private final TextField email = new TextField();
    private final PasswordField password = new PasswordField();
    private final PasswordField confirm = new PasswordField();
    private final VBox nameField;
    private final VBox confirmField;
    private final Label passwordHint = new Label();
    private final Label error = new Label();
    private final Button submit = new Button();
    private final Label switchPrompt = new Label();
    private final Hyperlink switchLink = new Hyperlink();
    private boolean signUp;

    public AuthView(int minPassword) {
        // Left: what the app is.
        Label mark = new Label("G");
        mark.getStyleClass().add("logo-mark");
        Label brand = new Label("GovAssist");
        brand.getStyleClass().add("auth-brand");
        HBox logo = new HBox(10, mark, brand);
        logo.setAlignment(Pos.CENTER_LEFT);
        Label pitch = ClauseCard.wrapped("Find the government schemes you qualify for — with the exact official rule behind every answer.");
        pitch.getStyleClass().add("auth-pitch");
        VBox points = new VBox(12,
                point("Nine central schemes, rules quoted word for word"),
                point("“Don't know” is never counted as “no”"),
                point("Save answers for each person in your family"));
        Region grow = new Region();
        VBox.setVgrow(grow, Priority.ALWAYS);
        Label note = ClauseCard.wrapped("Guidance, not a government decision.");
        note.getStyleClass().add("auth-note");
        VBox intro = new VBox(28, logo, pitch, points, grow, note);
        intro.getStyleClass().add("auth-intro");
        intro.setPrefWidth(440);
        intro.setMinWidth(380);

        // Right: the form.
        heading.getStyleClass().add("auth-heading");
        subheading.getStyleClass().add("muted");
        name.setPromptText("Your name");
        email.setPromptText("you@example.com");
        password.setPromptText("Password");
        confirm.setPromptText("Repeat the password");
        nameField = field("Name", name);
        confirmField = field("Confirm password", confirm);
        passwordHint.setText("At least " + minPassword + " characters.");
        passwordHint.getStyleClass().add("field-hint");
        VBox passwordField = field("Password", password);
        passwordField.getChildren().add(passwordHint);
        error.getStyleClass().add("auth-error");
        error.setWrapText(true);
        error.setManaged(false);
        error.setVisible(false);
        submit.getStyleClass().add("primary");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setDefaultButton(true);
        switchPrompt.getStyleClass().add("muted");
        HBox switcher = new HBox(2, switchPrompt, switchLink);
        switcher.setAlignment(Pos.CENTER);

        VBox form = new VBox(14, heading, subheading, nameField, field("Email", email), passwordField,
                confirmField, error, submit, switcher);
        form.getStyleClass().add("auth-card");
        form.setMaxWidth(380);
        form.setMaxHeight(Region.USE_PREF_SIZE);   // a card, not a full-height column
        form.setFillWidth(true);
        StackPane right = new StackPane(form);
        right.setPadding(new Insets(40));
        right.getStyleClass().add("auth-right");
        HBox.setHgrow(right, Priority.ALWAYS);

        getChildren().addAll(intro, right);
        setMode(false);
    }

    public Button submitButton() { return submit; }
    public Hyperlink switchLink() { return switchLink; }
    public boolean isSignUp() { return signUp; }
    public String name() { return name.getText(); }
    public String email() { return email.getText(); }
    public String password() { return password.getText(); }
    public String confirm() { return confirm.getText(); }

    public void setMode(boolean signUp) {
        this.signUp = signUp;
        heading.setText(signUp ? "Create your account" : "Welcome back");
        subheading.setText(signUp ? "It takes a minute. Your answers stay in your account." : "Sign in to continue.");
        submit.setText(signUp ? "Create account" : "Sign in");
        switchPrompt.setText(signUp ? "Already have an account?" : "New here?");
        switchLink.setText(signUp ? "Sign in" : "Create an account");
        for (VBox f : new VBox[] {nameField, confirmField}) {
            f.setVisible(signUp);
            f.setManaged(signUp);
        }
        passwordHint.setVisible(signUp);
        passwordHint.setManaged(signUp);
        showError(null);
        password.clear();
        confirm.clear();
    }

    public void showError(String message) {
        error.setText(message == null ? "" : message);
        error.setVisible(message != null);
        error.setManaged(message != null);
    }

    public void setBusy(boolean busy) {
        submit.setDisable(busy);
        submit.setText(busy ? "Please wait…" : signUp ? "Create account" : "Sign in");
    }

    private static VBox field(String label, javafx.scene.Node input) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(6, l, input);
    }

    private static HBox point(String text) {
        Label tick = new Label("✓");
        tick.getStyleClass().add("auth-tick");
        Label t = ClauseCard.wrapped(text);
        t.getStyleClass().add("auth-point");
        HBox row = new HBox(10, tick, t);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }
}
