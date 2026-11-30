package in.govassist;

/** Entry point for IDEs: a main class that does not extend Application avoids the JavaFX module check. */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) { App.main(args); }
}
