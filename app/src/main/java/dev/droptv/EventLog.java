package dev.droptv;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Locale;

/** Process-local, main-thread log. Both the clipboard and export use the same snapshot. */
final class EventLog {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
    private static final int MAX_CHARS = 65536;
    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private int length;
    private int version;

    void add(String message) {
        String clean = message.trim().replace("\r", "");
        if (clean.length() > 4096) clean = clean.substring(0, 4096) + "…";
        String entry = CLOCK.format(LocalTime.now()) + "  " + clean + "\n";
        lines.addLast(entry);
        length += entry.length();
        while (length > MAX_CHARS || lines.size() > 400) length -= lines.removeFirst().length();
        version++;
    }

    int version() { return version; }
    String snapshot() { return String.join("", lines); }

    void clear() {
        lines.clear();
        length = 0;
        version++;
    }
}
