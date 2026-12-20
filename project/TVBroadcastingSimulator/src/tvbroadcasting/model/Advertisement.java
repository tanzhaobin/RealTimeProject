package tvbroadcasting.model;

public class Advertisement {
    private final String title;
    private final int durationSeconds;

    public Advertisement(String title, int durationSeconds) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Advertisement title is required.");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Duration must be positive.");
        this.title = title;
        this.durationSeconds = durationSeconds;
    }

    public String getTitle() { return title; }
    public int getDurationSeconds() { return durationSeconds; }
}
