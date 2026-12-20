package tvbroadcasting.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * A TV programme with a title, category, start time, duration and calculated end time.
 * All accessors are synchronized because the broadcasting thread, the timetable
 * adjustment thread and the Swing thread can touch the same programme.
 */
public class Programme {
    public static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private String title;
    private String category;
    private int durationSeconds;
    private LocalDateTime startTime;
    private boolean skipped;
    private int totalDelaySeconds;

    public Programme(String title, String category, int durationSeconds, LocalDateTime startTime) {
        validate(title, durationSeconds, startTime);
        this.title = title.trim();
        this.category = normaliseCategory(category);
        this.durationSeconds = durationSeconds;
        this.startTime = startTime;
    }

    private static void validate(String title, int durationSeconds, LocalDateTime startTime) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required.");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Duration must be positive.");
        if (startTime == null) throw new IllegalArgumentException("Start time is required.");
    }

    private static String normaliseCategory(String category) {
        return (category == null || category.isBlank()) ? "General" : category.trim();
    }

    public static String format(LocalDateTime time) {
        return time == null ? "--:--:--" : time.format(TIME_FORMAT);
    }

    public synchronized String getTitle() { return title; }
    public synchronized String getCategory() { return category; }
    public synchronized int getDurationSeconds() { return durationSeconds; }
    public synchronized LocalDateTime getStartTime() { return startTime; }
    public synchronized LocalDateTime getEndTime() { return startTime.plusSeconds(durationSeconds); }
    public synchronized boolean isSkipped() { return skipped; }
    public synchronized int getTotalDelaySeconds() { return totalDelaySeconds; }

    public synchronized String getTimeRange() {
        return format(startTime) + " - " + format(getEndTime());
    }

    /** Edit all editable fields in one atomic step. */
    public synchronized void update(String newTitle, String newCategory, int newDuration, LocalDateTime newStart) {
        validate(newTitle, newDuration, newStart);
        this.title = newTitle.trim();
        this.category = normaliseCategory(newCategory);
        this.durationSeconds = newDuration;
        this.startTime = newStart;
    }

    /** Move the programme by a number of seconds (negative = earlier). */
    public synchronized void shift(long seconds) {
        startTime = startTime.plusSeconds(seconds);
    }

    /** Reported delay: moves the programme later and remembers the total delay. */
    public synchronized void addDelay(int delaySeconds) {
        shift(delaySeconds);
        totalDelaySeconds += delaySeconds;
    }

    /** The programme was interrupted and skipped: keep only the part that was actually aired. */
    public synchronized void markSkipped(int airedSeconds) {
        this.skipped = true;
        this.durationSeconds = Math.max(1, airedSeconds);
    }

    public synchronized void clearSkipped() { this.skipped = false; }

    /**
     * Not synchronized on purpose: each getter takes its own monitor one at a time,
     * so a.overlaps(b) and b.overlaps(a) running together can never deadlock.
     */
    public boolean overlaps(Programme other) {
        if (other == this) return false;
        LocalDateTime start1 = getStartTime();
        LocalDateTime end1 = getEndTime();
        LocalDateTime start2 = other.getStartTime();
        LocalDateTime end2 = other.getEndTime();
        return start1.isBefore(end2) && start2.isBefore(end1);
    }

    @Override
    public String toString() {
        return getTitle() + " (" + getTimeRange() + ")";
    }
}
