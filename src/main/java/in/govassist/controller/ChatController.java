package in.govassist.controller;

import in.govassist.dao.LlmException;
import in.govassist.service.ChatService;
import in.govassist.view.ChatView;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;

/** The model call takes seconds, so it runs off the UI thread and the window stays responsive. */
public final class ChatController {
    public ChatController(ChatView view, ChatService chat) {
        if (chat == null) return;   // no GROQ_API_KEY: the view is already disabled
        view.sendButton().setOnAction(e -> {
            String question = view.input().getText().trim();
            if (question.isEmpty()) return;
            view.input().clear();
            view.addQuestion(question);
            view.setBusy(true);
            CompletableFuture.supplyAsync(() -> chat.ask(question)).whenComplete((reply, error) -> Platform.runLater(() -> {
                view.setBusy(false);
                if (error == null) view.addReply(reply);
                else view.addError(message(error));
            }));
        });
    }

    private static String message(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof LlmException || cause instanceof IllegalArgumentException) return cause.getMessage();
        return "Something went wrong while answering. Please try again.";
    }
}
