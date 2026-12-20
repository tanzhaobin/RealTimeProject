package tvbroadcasting.model;

import java.util.concurrent.atomic.AtomicLong;

public class Programme {
    private static final AtomicLong ORDER_COUNTER = new AtomicLong();

    private final String title;
    private final String category;
    private final int durationSeconds;
    private long scheduleOrder;

    public Programme(String title, String category, int durationSeconds) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required.");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Duration must be positive.");
        this.title = title;
        this.category = (category == null || category.isBlank()) ? "General" : category;
        this.durationSeconds = durationSeconds;
        this.scheduleOrder = ORDER_COUNTER.incrementAndGet();
    }

    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public int getDurationSeconds() { return durationSeconds; }
    public long getScheduleOrder() { return scheduleOrder; }

    public synchronized void addDelay(int delaySeconds) {
        scheduleOrder += delaySeconds;
    }
}
