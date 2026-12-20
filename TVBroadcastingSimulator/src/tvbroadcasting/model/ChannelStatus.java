package tvbroadcasting.model;

/** Broadcasting status shown on the dashboard (Person 1). */
public enum ChannelStatus {
    STOPPED("Stopped"),
    BROADCASTING("Broadcasting"),
    ADVERTISEMENT("Advertisement"),
    STANDBY("Standby"),
    PAUSED("Paused"),
    EMERGENCY("Emergency"),
    COMPLETED("Completed");

    private final String label;

    ChannelStatus(String label) { this.label = label; }

    public String getLabel() { return label; }
}
