package tvbroadcasting.service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Thread-safe activity log. Every thread writes here; the interface listens and shows the lines. */
public class ActivityLog {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_ENTRIES = 500;

    private final List<String> entries = new ArrayList<>();
    private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean consoleEcho = true;

    public void setConsoleEcho(boolean consoleEcho) { this.consoleEcho = consoleEcho; }

    public void log(String tag, String message) {
        String line = "[" + LocalTime.now().format(FORMAT) + "] " + String.format("%-10s", tag) + message;
        synchronized (entries) {
            entries.add(line);
            if (entries.size() > MAX_ENTRIES) entries.remove(0);
        }
        if (consoleEcho) System.out.println(line);
        for (Consumer<String> listener : listeners) listener.accept(line);
    }

    public List<String> getEntries() {
        synchronized (entries) { return new ArrayList<>(entries); }
    }

    public void addListener(Consumer<String> listener) { listeners.add(listener); }
}
