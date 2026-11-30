package in.govassist.controller;

import in.govassist.dao.DataAccessException;
import in.govassist.model.User;
import in.govassist.service.AuthService;
import in.govassist.view.AuthView;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javafx.application.Platform;

/** Hashing a password and a database round trip take a moment, so they run off the UI thread. */
public final class AuthController {
    public AuthController(AuthView view, AuthService auth, Consumer<User> onSignedIn) {
        view.switchLink().setOnAction(e -> view.setMode(!view.isSignUp()));
        view.submitButton().setOnAction(e -> {
            if (view.isSignUp() && !view.password().equals(view.confirm())) {
                view.showError("The two passwords do not match.");
                return;
            }
            boolean signUp = view.isSignUp();
            String name = view.name(), email = view.email(), password = view.password();
            view.showError(null);
            view.setBusy(true);
            CompletableFuture.supplyAsync(() -> signUp ? auth.register(name, email, password) : auth.login(email, password))
                    .whenComplete((user, error) -> Platform.runLater(() -> {
                        view.setBusy(false);
                        if (error == null) onSignedIn.accept(user);
                        else view.showError(message(error));
                    }));
        });
    }

    private static String message(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof IllegalArgumentException) return cause.getMessage();
        if (cause instanceof DataAccessException) return "Could not reach the database. Check your connection and try again.";
        return "Something went wrong. Please try again.";
    }
}
