package tvbroadcasting.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.AdjustmentReport;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.EmergencyAlert;

/**
 * Starts, stops and joins all background threads (Person 5).
 * One ReentrantLock (controllerLock) protects the controller's own task and thread lists.
 */
public class ThreadController {
    private final ChannelManager channelManager;
    private final ConcurrencyManager concurrencyManager = new ConcurrencyManager();
    private final ActivityLog log;

    private final Map<String, BroadcastingTask> broadcastingTasks = new HashMap<>();
    private final Map<Integer, Thread> emergencyThreads = new HashMap<>();
    private final List<Thread> backgroundThreads = new ArrayList<>();
    private final List<EmergencyAlert> alertHistory = new CopyOnWriteArrayList<>();
    private final ReentrantLock controllerLock = new ReentrantLock();
    private volatile Runnable uiRefresh = () -> {};

    public ThreadController(ChannelManager channelManager, ActivityLog log) {
        this.channelManager = channelManager;
        this.log = log;
    }

    public ConcurrencyManager getConcurrencyManager() { return concurrencyManager; }
    public ActivityLog getLog() { return log; }
    public List<EmergencyAlert> getAlertHistory() { return alertHistory; }

    public List<EmergencyAlert> getLiveAlerts() {
        return alertHistory.stream().filter(EmergencyAlert::isLive).collect(Collectors.toList());
    }

    public void setUiRefresh(Runnable uiRefresh) {
        this.uiRefresh = uiRefresh == null ? () -> {} : uiRefresh;
    }

    private Runnable refresh() { return () -> uiRefresh.run(); }

    // ------------------------------------------------------------------ broadcasting

    public void startAllChannels() {
        for (Channel channel : channelManager.getAllChannels()) startChannel(channel);
    }

    /** Returns false if the channel is already broadcasting. */
    public boolean startChannel(Channel channel) {
        controllerLock.lock();
        try {
            if (channel.isRunning()) return false;
            BroadcastingTask task = new BroadcastingTask(channel, refresh(), log);
            broadcastingTasks.put(channel.getId(), task);
            registerLocked(task.start());
            return true;
        } finally {
            controllerLock.unlock();
        }
    }

    public void stopAllChannels() {
        controllerLock.lock();
        try {
            broadcastingTasks.values().forEach(BroadcastingTask::stop);
        } finally {
            controllerLock.unlock();
        }
    }

    public void stopChannel(Channel channel) {
        controllerLock.lock();
        try {
            BroadcastingTask task = broadcastingTasks.get(channel.getId());
            if (task != null) task.stop();
        } finally {
            controllerLock.unlock();
        }
    }

    public void togglePause(Channel channel) {
        if (channel.isPaused()) {
            channel.resume();
            log.log("BROADCAST", channel.getName() + ": resumed");
        } else if (channel.isRunning()) {
            channel.pause();
            log.log("BROADCAST", channel.getName() + ": paused");
        }
        uiRefresh.run();
    }

    // ------------------------------------------------------------------ emergency + timetable threads

    /** Starts an emergency announcement thread for the given channels and returns it (so it can be joined). */
    public Thread startEmergency(List<Channel> channels, EmergencyAlert alert, EmergencyDecisionHandler handler) {
        alertHistory.add(alert);
        Thread thread = new Thread(new EmergencyTask(channels, alert, handler, refresh(), log),
                "Emergency-" + alert.getId());
        controllerLock.lock();
        try {
            emergencyThreads.put(alert.getId(), thread);
            registerLocked(thread);
            thread.start();
        } finally {
            controllerLock.unlock();
        }
        return thread;
    }

    /** Ends an announcement before its duration is over (interrupts the emergency thread). */
    public void endEmergencyEarly(EmergencyAlert alert) {
        controllerLock.lock();
        try {
            Thread thread = emergencyThreads.get(alert.getId());
            if (thread != null && alert.getState() == EmergencyAlert.State.ACTIVE) thread.interrupt();
        } finally {
            controllerLock.unlock();
        }
    }

    public Thread adjustTimetable(Channel channel, int delaySeconds, String reason, Consumer<AdjustmentReport> onComplete) {
        Thread thread = new Thread(new TimetableAdjustmentTask(channel, delaySeconds, reason, concurrencyManager,
                refresh(), log, onComplete), "Schedule-Adjustment-" + channel.getId());
        controllerLock.lock();
        try {
            registerLocked(thread);
            thread.start();
        } finally {
            controllerLock.unlock();
        }
        return thread;
    }

    private void registerLocked(Thread thread) {
        backgroundThreads.removeIf(t -> !t.isAlive() && t != thread);
        backgroundThreads.add(thread);
    }

    // ------------------------------------------------------------------ joining threads

    /** Blocks until all known threads finish (or the timeout passes). Returns threads that are still alive. */
    public List<Thread> joinAllThreads(long timeoutMillis) {
        List<Thread> snapshot;
        controllerLock.lock();
        try { snapshot = new ArrayList<>(backgroundThreads); }
        finally { controllerLock.unlock(); }
        return concurrencyManager.joinAll(snapshot, timeoutMillis);
    }

    /** Join on a helper thread so the Swing interface does not freeze while the application closes. */
    public Thread joinAllThreadsAsync() {
        Thread joiner = new Thread(() -> {
            List<Thread> stillRunning = joinAllThreads(4000);
            log.log("THREAD", stillRunning.isEmpty()
                    ? "All background threads joined. Shutdown is clean."
                    : stillRunning.size() + " thread(s) did not finish within the time limit.");
        }, "Thread-Join-Coordinator");
        joiner.start();
        return joiner;
    }

    // ------------------------------------------------------------------ Lock framework / parallel streams demos

    /** tryLock prevents waiting forever if the shared schedule is busy. */
    public boolean demonstrateTryLock(Channel channel) {
        if (!channel.tryLockSchedule()) {
            log.log("LOCK", channel.getName() + ": schedule is busy, retry later (tryLock failed without blocking)");
            return false;
        }
        try {
            log.log("LOCK", channel.getName() + ": schedule accessed safely with tryLock");
            return true;
        } finally {
            channel.unlockSchedule();
        }
    }

    public void testParallelStreams(ScheduleManager scheduleManager) {
        channelManager.getAllChannels().parallelStream()
                .map(scheduleManager::getParallelScheduleSummary)
                .forEach(summary -> log.log("PARALLEL", summary));
    }
}
