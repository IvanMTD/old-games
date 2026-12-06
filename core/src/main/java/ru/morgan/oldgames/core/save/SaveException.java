package ru.morgan.oldgames.core.save;

/** Ошибка хранилища. Пользователю показывается понятный текст без стека. */
public class SaveException extends RuntimeException {

    public SaveException(String message, Throwable cause) {
        super(message, cause);
    }

    public SaveException(String message) {
        super(message);
    }
}
