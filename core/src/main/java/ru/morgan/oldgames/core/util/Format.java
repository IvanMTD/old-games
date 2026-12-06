package ru.morgan.oldgames.core.util;

import java.time.format.DateTimeFormatter;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

/** Форматирование чисел и времени для интерфейса. */
public final class Format {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.ROOT)
                    .withZone(ZoneId.systemDefault());

    private Format() {
    }

    /** Очки с разделителем разрядов: {@code 1 886 100}. */
    public static String score(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder builder = new StringBuilder(digits.length() + digits.length() / 3);
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                builder.append(' ');
            }
            builder.append(digits.charAt(i));
        }
        return value < 0L ? "-" + builder : builder.toString();
    }

    /** Длительность {@code mm:ss} (минуты не ограничены). */
    public static String time(long millis) {
        long totalSeconds = Math.max(0L, millis) / 1000L;
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
    }

    public static String dateTime(Instant instant) {
        return instant == null ? "—" : DATE_TIME.format(instant);
    }
}
