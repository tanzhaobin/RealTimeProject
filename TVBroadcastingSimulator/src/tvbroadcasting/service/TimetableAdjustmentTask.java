package tvbroadcasting.service;

import java.util.Optional;
import java.util.function.Consumer;
import tvbroadcasting.model.AdjustmentReport;
import tvbroadcasting.model.Channel;

/**
 * Applies a reported delay to the upcoming timetable in its own thread (Person 4).
 * The channel's schedule lock is requested with a time limit, so the task reports "busy"
 * instead of waiting forever if another thread keeps the lock.
 */
public class TimetableAdjustmentTask implements Runnable {
    private static final long LOCK_TIMEOUT_MILLIS = 3000;

    private final Channel channel;
    private final int delaySeconds;
    private final String reason;
    private final ConcurrencyManager concurrency;
    private final Runnable uiRefresh;
    private final ActivityLog log;
    private final Consumer<AdjustmentReport> onComplete;

    public TimetableAdjustmentTask(Channel channel, int delaySeconds, String reason, ConcurrencyManager concurrency,
                                   Runnable uiRefresh, ActivityLog log, Consumer<AdjustmentReport> onComplete) {
        this.channel = channel;
        this.delaySeconds = delaySeconds;
        this.reason = reason;
        this.concurrency = concurrency;
        this.uiRefresh = uiRefresh;
        this.log = log;
        this.onComplete = onComplete;
    }

    @Override
    public void run() {
        log.log("SCHEDULE", channel.getName() + ": delay of " + delaySeconds + "s reported (" + reason + ")");
        Optional<AdjustmentReport> result = concurrency.withChannelLock(channel, LOCK_TIMEOUT_MILLIS,
                () -> channel.addDelayToUpcoming(delaySeconds, reason));
        AdjustmentReport report = result.orElseGet(() -> AdjustmentReport.failed(channel.getName(), delaySeconds,
                reason, "the timetable is busy, please try again"));
        log.log("SCHEDULE", report.getSummary());
        uiRefresh.run();
        if (onComplete != null) onComplete.accept(report);
    }
}
