package tvbroadcasting.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of an automatic timetable adjustment (Person 4).
 * Lists every programme whose start/end time moved so the administrator can see what changed.
 */
public class AdjustmentReport {
    private final String channelName;
    private final int delaySeconds;
    private final String reason;
    private final LocalDateTime time = LocalDateTime.now().withNano(0);
    private final List<String> changes = new ArrayList<>();
    private int conflictsResolved;
    private boolean success = true;
    private String note = "";

    public AdjustmentReport(String channelName, int delaySeconds, String reason) {
        this.channelName = channelName;
        this.delaySeconds = delaySeconds;
        this.reason = reason;
    }

    public static AdjustmentReport failed(String channelName, int delaySeconds, String reason, String note) {
        AdjustmentReport report = new AdjustmentReport(channelName, delaySeconds, reason);
        report.success = false;
        report.note = note;
        return report;
    }

    public void addChange(String line) { changes.add(line); }
    public void setConflictsResolved(int count) { this.conflictsResolved = count; }
    public void setNote(String note) { this.note = note; }

    public String getChannelName() { return channelName; }
    public int getDelaySeconds() { return delaySeconds; }
    public String getReason() { return reason; }
    public LocalDateTime getTime() { return time; }
    public List<String> getChanges() { return Collections.unmodifiableList(changes); }
    public int getAffectedCount() { return changes.size(); }
    public int getConflictsResolved() { return conflictsResolved; }
    public boolean isSuccess() { return success; }
    public String getNote() { return note; }

    public String getSummary() {
        if (!success) return channelName + ": adjustment failed - " + note;
        if (changes.isEmpty()) return channelName + ": no upcoming programmes to adjust. " + note;
        return channelName + ": " + changes.size() + " programme(s) delayed by " + delaySeconds + "s"
                + (conflictsResolved > 0 ? ", " + conflictsResolved + " conflict(s) resolved" : ", no conflicts");
    }

    public String toDetailText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Channel: ").append(channelName).append('\n');
        sb.append("Reported delay: ").append(delaySeconds).append(" seconds (").append(reason).append(")\n");
        sb.append("Result: ").append(getSummary()).append("\n\n");
        for (String change : changes) sb.append("  ").append(change).append('\n');
        return sb.toString();
    }
}
