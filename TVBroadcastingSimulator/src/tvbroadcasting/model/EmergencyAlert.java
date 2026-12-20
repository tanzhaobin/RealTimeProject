package tvbroadcasting.model;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Describes one emergency announcement: what happened, how serious it is,
 * what is shown on air and how long it lasts (Person 4).
 */
public class EmergencyAlert {
    public enum Type {
        SEVERE_WEATHER("Severe Weather", "Severe thunderstorm warning in effect. Stay indoors and avoid unnecessary travel."),
        FLOOD("Flood", "Flash flood warning. Move to higher ground and avoid flooded roads."),
        FIRE("Fire", "Fire reported in the area. Follow instructions from the fire department."),
        EARTHQUAKE("Earthquake", "Earthquake detected. Drop, cover and hold on. Stay away from windows."),
        SECURITY("Security Threat", "Security alert issued. Remain calm and follow police instructions."),
        HEALTH("Health Alert", "Public health notice. Please follow guidance from the health authority."),
        POWER_OUTAGE("Power Outage", "Power outage in progress. Technicians are working to restore supply."),
        GENERAL("General Announcement", "Important announcement. Please stay tuned for more information.");

        private final String label;
        private final String sampleMessage;

        Type(String label, String sampleMessage) {
            this.label = label;
            this.sampleMessage = sampleMessage;
        }

        public String getLabel() { return label; }
        public String getSampleMessage() { return sampleMessage; }
        @Override public String toString() { return label; }
    }

    public enum Severity {
        ADVISORY("Advisory"), WARNING("Warning"), CRITICAL("Critical");

        private final String label;
        Severity(String label) { this.label = label; }
        public String getLabel() { return label; }
        @Override public String toString() { return label; }
    }

    public enum State {
        ACTIVE("On air"),
        AWAITING_DECISION("Awaiting decision"),
        RESUMED("Finished - programme resumed"),
        SKIPPED("Finished - programme skipped"),
        COMPLETED("Finished"),
        REJECTED("Not broadcast");

        private final String label;
        State(String label) { this.label = label; }
        public String getLabel() { return label; }
        public boolean isLive() { return this == ACTIVE || this == AWAITING_DECISION; }
    }

    private static final AtomicInteger COUNTER = new AtomicInteger();

    private final int id = COUNTER.incrementAndGet();
    private final Type type;
    private final Severity severity;
    private final String message;
    private final int durationSeconds;
    private final String targetNames;
    private final LocalDateTime issuedAt = LocalDateTime.now().withNano(0);
    private volatile int remainingSeconds;
    private volatile State state = State.ACTIVE;

    public EmergencyAlert(Type type, Severity severity, String message, int durationSeconds, String targetNames) {
        if (message == null || message.isBlank()) throw new IllegalArgumentException("Emergency message is required.");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Emergency duration must be positive.");
        this.type = type;
        this.severity = severity;
        this.message = message.trim();
        this.durationSeconds = durationSeconds;
        this.targetNames = targetNames;
        this.remainingSeconds = durationSeconds;
    }

    public int getId() { return id; }
    public Type getType() { return type; }
    public Severity getSeverity() { return severity; }
    public String getMessage() { return message; }
    public int getDurationSeconds() { return durationSeconds; }
    public String getTargetNames() { return targetNames; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public int getRemainingSeconds() { return remainingSeconds; }
    public State getState() { return state; }

    public void setRemainingSeconds(int remainingSeconds) { this.remainingSeconds = remainingSeconds; }
    public void setState(State state) { this.state = state; }

    public boolean isLive() { return state.isLive(); }

    /** Short headline, e.g. "SEVERE WEATHER  |  CRITICAL". */
    public String getHeadline() {
        return type.getLabel().toUpperCase() + "  |  " + severity.getLabel().toUpperCase();
    }
}
