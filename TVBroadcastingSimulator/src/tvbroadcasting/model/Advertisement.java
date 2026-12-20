package tvbroadcasting.model;

/**
 * An advertisement placed in a channel's break queue (Person 3).
 * An advertisement can be booked for several breaks (plays).
 */
public class Advertisement {
    private final String title;
    private final int durationSeconds;
    private int remainingPlays;

    public Advertisement(String title, int durationSeconds) {
        this(title, durationSeconds, 1);
    }

    public Advertisement(String title, int durationSeconds, int plays) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Advertisement title is required.");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Duration must be positive.");
        if (plays <= 0) throw new IllegalArgumentException("Plays must be positive.");
        this.title = title.trim();
        this.durationSeconds = durationSeconds;
        this.remainingPlays = plays;
    }

    public String getTitle() { return title; }
    public int getDurationSeconds() { return durationSeconds; }
    public synchronized int getRemainingPlays() { return remainingPlays; }

    /** Uses one play and returns how many plays are still left afterwards. */
    public synchronized int useOnePlay() {
        if (remainingPlays > 0) remainingPlays--;
        return remainingPlays;
    }
}
