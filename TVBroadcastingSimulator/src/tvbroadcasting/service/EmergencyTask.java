package tvbroadcasting.service;

import java.util.ArrayList;
import java.util.List;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.EmergencyAlert;

/**
 * Emergency announcement thread (Person 4).
 *
 * 1. beginEmergency() on each target channel: the broadcasting thread pauses (wait()) at once.
 * 2. The announcement stays on air for its duration; the alert's countdown is updated every second.
 * 3. The administrator chooses Resume (continue where it stopped) or Skip (go to the next programme).
 * 4. finishEmergency() calls notifyAll() so the broadcasting threads wake up and continue.
 *
 * finishEmergency() is always called (finally block) so a channel can never stay frozen.
 */
public class EmergencyTask implements Runnable {
    private final List<Channel> channels;
    private final EmergencyAlert alert;
    private final EmergencyDecisionHandler decisionHandler;
    private final Runnable uiRefresh;
    private final ActivityLog log;

    public EmergencyTask(List<Channel> channels, EmergencyAlert alert, EmergencyDecisionHandler decisionHandler,
                         Runnable uiRefresh, ActivityLog log) {
        this.channels = channels;
        this.alert = alert;
        this.decisionHandler = decisionHandler;
        this.uiRefresh = uiRefresh;
        this.log = log;
    }

    @Override
    public void run() {
        List<Channel> active = new ArrayList<>();
        for (Channel channel : channels) {
            if (channel.beginEmergency(alert)) active.add(channel);
        }
        if (active.isEmpty()) {
            alert.setState(EmergencyAlert.State.REJECTED);
            log.log("EMERGENCY", "Alert #" + alert.getId() + " not broadcast: channel already in an emergency");
            uiRefresh.run();
            return;
        }

        boolean skip = false;
        try {
            alert.setState(EmergencyAlert.State.ACTIVE);
            log.log("EMERGENCY", "#" + alert.getId() + " " + alert.getType().getLabel() + " (" + alert.getSeverity().getLabel()
                    + ") on " + alert.getTargetNames() + " for " + alert.getDurationSeconds() + "s: " + alert.getMessage());
            uiRefresh.run();

            countdown();

            List<Channel> affected = new ArrayList<>();
            for (Channel channel : active) {
                if (channel.isRunning() && channel.getCurrentProgramme() != null) affected.add(channel);
            }
            EmergencyDecisionHandler.Decision decision = EmergencyDecisionHandler.Decision.RESUME;
            if (!affected.isEmpty()) {
                alert.setState(EmergencyAlert.State.AWAITING_DECISION);
                uiRefresh.run();
                try {
                    decision = decisionHandler.decide(alert, affected);
                } catch (RuntimeException e) {
                    decision = EmergencyDecisionHandler.Decision.RESUME;   // never leave a channel frozen
                }
            }
            skip = decision == EmergencyDecisionHandler.Decision.SKIP && !affected.isEmpty();
            for (Channel channel : active) {
                channel.finishEmergency(skip && affected.contains(channel));
            }
            alert.setState(affected.isEmpty() ? EmergencyAlert.State.COMPLETED
                    : skip ? EmergencyAlert.State.SKIPPED : EmergencyAlert.State.RESUMED);
            log.log("EMERGENCY", "#" + alert.getId() + " finished: " + alert.getState().getLabel());
        } finally {
            for (Channel channel : active) {
                if (channel.getActiveAlert() == alert) channel.finishEmergency(false);   // safety net
            }
            alert.setRemainingSeconds(0);
            uiRefresh.run();
        }
    }

    private void countdown() {
        try {
            for (int seconds = alert.getDurationSeconds(); seconds > 0; seconds--) {
                alert.setRemainingSeconds(seconds);
                uiRefresh.run();
                Thread.sleep(1000);
            }
        } catch (InterruptedException e) {
            // The administrator ended the announcement early.
            Thread.interrupted();
            log.log("EMERGENCY", "#" + alert.getId() + " ended early by the administrator");
        }
        alert.setRemainingSeconds(0);
    }
}
