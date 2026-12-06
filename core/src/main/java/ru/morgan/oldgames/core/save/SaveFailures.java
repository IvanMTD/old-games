package ru.morgan.oldgames.core.save;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/** Разворачивает обёртки {@link CompletionException}/{@link ExecutionException}. */
public final class SaveFailures {

    private SaveFailures() {
    }

    public static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    public static String message(Throwable throwable) {
        Throwable cause = unwrap(throwable);
        String message = cause.getMessage();
        return message == null || message.isBlank() ? "Неизвестная ошибка хранилища" : message;
    }
}
