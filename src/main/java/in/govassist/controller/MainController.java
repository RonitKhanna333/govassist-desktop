package in.govassist.controller;

import in.govassist.model.Profile;
import in.govassist.model.User;
import in.govassist.service.CallService;
import in.govassist.service.ChatService;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import in.govassist.view.CallView;
import in.govassist.view.ChatView;
import in.govassist.view.CheckView;
import in.govassist.view.DashboardView;
import in.govassist.view.FamilyView;
import in.govassist.view.Icons;
import in.govassist.view.SchemesView;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** The app shell: sidebar navigation, a top bar with search, and one page per view/controller pair. */
public final class MainController {
    private record Page(String title, String subtitle, String icon, Node content) {}

    private final BorderPane root = new BorderPane();
    private final Map<String, ToggleButton> navItems = new LinkedHashMap<>();
    private final Label pageTitle = new Label();
    private final Label pageSubtitle = new Label();
    private final StackPane content = new StackPane();

    /** chat is null when GROQ_API_KEY is not set; the Ask page then explains how to turn it on. */
    /** calls is null when BLAND_API_KEY is not set; the Phone call page then explains how to turn it on. */
    public MainController(User user, EligibilityService eligibility, ProfileService profiles, ChatService chat,
                          CallService calls, Consumer<String> openUrl, Runnable signOut) {
        AppState state = new AppState();
        DashboardView dashboard = new DashboardView();
        SchemesView schemes = new SchemesView(openUrl);
        CheckView check = new CheckView(eligibility.questions(), openUrl);
        ChatView ask = new ChatView(chat != null, openUrl);
        FamilyView family = new FamilyView(state.people);
        CallView phone = new CallView(calls != null);
        new SchemesController(schemes, eligibility);
        new CheckController(check, eligibility, profiles, state);
        new ChatController(ask, chat);
        new FamilyController(family, profiles, state);
        new CallController(phone, calls, state, eligibility.questions());
        new DashboardController(dashboard, eligibility, profiles, state, () -> navigate("Check eligibility"));

        Map<String, Page> pages = new LinkedHashMap<>();
        pages.put("Dashboard", new Page("Dashboard", "Your schemes at a glance", Icons.DASHBOARD, dashboard));
        pages.put("Schemes", new Page("Schemes", "Every scheme and the official rules behind it", Icons.SCHEMES, schemes));
        pages.put("Check eligibility", new Page("Check eligibility",
                "Answer what you know. Each verdict shows the exact rule it rests on.", Icons.CHECK, check));
        pages.put("Ask", new Page("Ask about any scheme", "Answers come only from the official rules", Icons.CHAT, ask));
        pages.put("Phone call", new Page("Phone call", "Answer the questions on a call instead of typing",
                Icons.PHONE, phone));
        pages.put("Family", new Page("Family", "People and family members, saved in the database", Icons.PEOPLE, family));

        root.setLeft(sidebar(pages, state, user, signOut));
        VBox main = new VBox(topBar(schemes, state), content);
        VBox.setVgrow(content, Priority.ALWAYS);
        content.getStyleClass().add("content");
        root.setCenter(main);
        navigate("Dashboard");
    }

    public Parent view() { return root; }

    private void navigate(String page) { navItems.get(page).setSelected(true); }

    private Node sidebar(Map<String, Page> pages, AppState state, User account, Runnable signOut) {
        Label mark = new Label("G");
        mark.getStyleClass().add("logo-mark");
        Label name = new Label("GovAssist");
        name.getStyleClass().add("logo-text");
        HBox logo = new HBox(10, mark, name);
        logo.setAlignment(Pos.CENTER_LEFT);
        logo.getStyleClass().add("logo");

        Label menu = new Label("MENU");
        menu.getStyleClass().add("nav-section");
        VBox nav = new VBox(4, logo, menu);
        ToggleGroup group = new ToggleGroup();
        pages.forEach((key, page) -> {
            ToggleButton item = new ToggleButton(key, Icons.of(page.icon(), 18, "nav-icon"));
            item.setToggleGroup(group);
            item.getStyleClass().add("nav-item");
            item.setMaxWidth(Double.MAX_VALUE);
            item.setGraphicTextGap(12);
            item.setUserData(page);
            navItems.put(key, item);
            nav.getChildren().add(item);
        });
        group.selectedToggleProperty().addListener((o, previous, selected) -> {
            if (selected == null) {
                previous.setSelected(true);   // one page is always shown
                return;
            }
            Page page = (Page) selected.getUserData();
            pageTitle.setText(page.title());
            pageSubtitle.setText(page.subtitle());
            content.getChildren().setAll(page.content());
        });

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Label avatar = new Label();
        avatar.getStyleClass().add("avatar");
        Label who = new Label();
        who.getStyleClass().add("user-name");
        Label whoNote = new Label();
        whoNote.getStyleClass().add("user-note");
        Runnable showPerson = () -> {
            Profile p = state.person.get();
            avatar.setText(p == null ? "?" : p.name().substring(0, 1).toUpperCase());
            who.setText(p == null ? "No one selected" : p.name());
            whoNote.setText(p == null ? "Pick a person to check" : p.relation() == null ? "Household head" : p.relation());
        };
        state.person.addListener((o, a, b) -> showPerson.run());
        showPerson.run();
        HBox user = new HBox(10, avatar, new VBox(1, who, whoNote));
        user.setAlignment(Pos.CENTER_LEFT);
        user.getStyleClass().add("user-card");
        user.setOnMouseClicked(e -> navigate("Family"));

        Label signedIn = new Label(account.email());
        signedIn.getStyleClass().add("account-email");
        javafx.scene.control.Hyperlink out = new javafx.scene.control.Hyperlink("Sign out");
        out.getStyleClass().add("sign-out");
        out.setOnAction(e -> signOut.run());
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox accountRow = new HBox(6, signedIn, gap, out);
        accountRow.setAlignment(Pos.CENTER_LEFT);
        accountRow.getStyleClass().add("account-row");

        Label disclaimer = new Label("Guidance, not a government decision. Rules are quoted from official documents "
                + "but have not all been reviewed by a person yet.");
        disclaimer.getStyleClass().add("sidebar-footer");
        disclaimer.setWrapText(true);

        nav.getChildren().addAll(spacer, user, accountRow, disclaimer);
        nav.getStyleClass().add("sidebar");
        return nav;
    }

    private Node topBar(SchemesView schemes, AppState state) {
        pageTitle.getStyleClass().add("page-title");
        pageSubtitle.getStyleClass().add("page-subtitle");
        VBox titles = new VBox(1, pageTitle, pageSubtitle);

        TextField search = new TextField();
        search.setPromptText("Search schemes and rules…");
        search.getStyleClass().add("search-field");
        HBox.setHgrow(search, Priority.ALWAYS);
        HBox searchBox = new HBox(8, Icons.of(Icons.SEARCH, 16, "search-icon"), search);
        searchBox.setAlignment(Pos.CENTER_LEFT);
        searchBox.getStyleClass().add("search-box");
        searchBox.setPrefWidth(320);
        search.setOnAction(e -> {
            navigate("Schemes");
            schemes.search().setText(search.getText());
        });

        Label avatar = new Label();
        avatar.getStyleClass().addAll("avatar", "avatar-small");
        avatar.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> state.person.get() == null ? "?" : state.person.get().name().substring(0, 1).toUpperCase(),
                state.person));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(16, titles, spacer, searchBox, avatar);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("topbar");
        return bar;
    }
}
