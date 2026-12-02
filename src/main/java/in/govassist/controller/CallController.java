package in.govassist.controller;

import in.govassist.dao.DataAccessException;
import in.govassist.dao.VoiceClient;
import in.govassist.model.Profile;
import in.govassist.service.CallService;
import in.govassist.view.CallView;
import in.govassist.view.Dialogs;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.util.Duration;

/** Provider calls run off the UI thread; while a call is in progress the page checks it every 20 seconds. */
public final class CallController {
    private final CallView view;
    private final CallService calls;
    private final AppState state;

    public CallController(CallView view, CallService calls, AppState state, List<in.govassist.model.AttributeSpec> specs) {
        this.view = view;
        this.calls = calls;
        this.state = state;
        view.setSpecs(specs);
        state.person.addListener((o, a, b) -> reload());
        state.answersSaved.addListener((o, a, b) -> reload());
        view.parentProperty().addListener((o, a, shown) -> { if (shown != null) reload(); });   // page opened
        reload();
        if (calls == null) return;   // no BLAND_API_KEY: the view explains how to turn calling on

        view.setSignedIn(!calls.needsSignIn());
        view.callButton().setOnAction(e -> placeCall());
        view.refreshButton().setOnAction(e -> sync(true));
        Timeline poll = new Timeline(new KeyFrame(Duration.seconds(20), e -> {
            if (inProgress()) sync(false);
        }));
        poll.setCycleCount(Timeline.INDEFINITE);
        poll.play();
    }

    private void placeCall() {
        Profile p = state.person.get();
        if (p == null) {
            Dialogs.error("Pick a person first, on the Family or Check eligibility page.");
            return;
        }
        String phone;
        try {
            phone = CallService.normalizePhone(view.phone().getText());
        } catch (IllegalArgumentException e) {
            Dialogs.error(e.getMessage());
            return;
        }
        if (!Dialogs.confirm("Place a real phone call to " + phone + " now?\n\nCalls are billed per minute to the "
                + "Bland account behind the GovAssist website (or BLAND_API_KEY).")) return;
        String language = view.language();
        String password = view.password().getText();
        view.setStatus("Placing the call…");
        background(() -> {
            if (calls.needsSignIn() && !password.isEmpty()) calls.signIn(phone, password);   // empty: account-free call
            return calls.placeCall(p.id(), p.name(), phone, language);
        }, r -> {
            view.password().clear();
            view.setSignedIn(!calls.needsSignIn());
            view.consent().setSelected(false);
            view.setStatus("Calling " + phone + ". Answer your phone; this page updates when the call ends.");
            reload();
        });
    }

    private void sync(boolean manual) {
        Profile p = state.person.get();
        if (p == null) return;
        if (manual) view.setStatus("Checking the call…");
        background(() -> calls.sync(p.id()), saved -> {
            if (saved > 0) {
                view.setStatus(saved + " answer" + (saved == 1 ? "" : "s") + " from the call saved for " + p.name() + ".");
                state.answersSaved.set(state.answersSaved.get() + 1);   // dashboard and check page reload
            } else if (manual) {
                view.setStatus(inProgress() ? "The call has not ended yet." : "Up to date.");
            }
            reload();
        });
    }

    private void reload() {
        Profile p = state.person.get();
        Dialogs.guard(() -> {
            if (p == null || calls == null) {
                view.setPerson(p == null ? null : p.name(), List.of());
                view.setHistory(List.of());
                return;
            }
            view.setPerson(p.name(), calls.pendingQuestions(p.id()));
            view.setHistory(calls.history(p.id()));
        });
    }

    private boolean inProgress() {
        Profile p = state.person.get();
        if (p == null) return false;
        try {
            return calls.history(p.id()).stream().anyMatch(c -> c.status().equals("requested"));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private <T> void background(Supplier<T> work, java.util.function.Consumer<T> done) {
        CompletableFuture.supplyAsync(work).whenComplete((result, error) -> Platform.runLater(() -> {
            if (error == null) {
                done.accept(result);
                return;
            }
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            String message = cause instanceof IllegalArgumentException || cause instanceof VoiceClient.VoiceException
                    ? cause.getMessage()
                    : cause instanceof DataAccessException ? "Could not reach the database." : "Something went wrong.";
            view.setStatus(message);
            view.setSignedIn(!calls.needsSignIn());   // a rejected password or ended session shows the field again
            reload();
        }));
    }
}
