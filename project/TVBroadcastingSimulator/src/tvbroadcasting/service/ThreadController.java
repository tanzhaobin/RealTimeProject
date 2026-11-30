package tvbroadcasting.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.manager.ScheduleManager;
import java.util.concurrent.locks.ReentrantLock;

public class ThreadController {
    private final ChannelManager channelManager;
    private final Map<String, BroadcastingTask> broadcastingTasks = new HashMap<>();
    private final List<Thread> backgroundThreads = new ArrayList<>();
    private final ReentrantLock controllerLock = new ReentrantLock();
    private Runnable uiRefresh = () -> {};

    public ThreadController(ChannelManager channelManager) {
        this.channelManager = channelManager;
    }

    public void setUiRefresh(Runnable uiRefresh) {
        this.uiRefresh = uiRefresh == null ? () -> {} : uiRefresh;
    }

    public void startAllChannels() {
        controllerLock.lock();
        try {
            for (Channel channel : channelManager.getAllChannels()) {
                if (channel.isRunning()) continue;
                BroadcastingTask task = new BroadcastingTask(channel, uiRefresh);
                broadcastingTasks.put(channel.getId(), task);
                Thread thread = task.start();
                backgroundThreads.add(thread);
            }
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

    public void startEmergency(Channel channel, String message, java.awt.Component parent) {
        Thread thread = new Thread(
                new EmergencyTask(channel, message, uiRefresh, parent),
                "Emergency-" + channel.getId());
        registerAndStart(thread);
    }

    public void adjustTimetable(Channel channel, int delaySeconds) {
        Thread thread = new Thread(
                new TimetableAdjustmentTask(channel, delaySeconds, uiRefresh),
                "Schedule-Adjustment-" + channel.getId());
        registerAndStart(thread);
    }

    private synchronized void registerAndStart(Thread thread) {
        backgroundThreads.add(thread);
        thread.start();
    }

    // Join on a helper thread so the Swing interface does not freeze.
    public void joinAllThreadsAsync() {
        Thread joiner = new Thread(() -> {
            List<Thread> snapshot;
            synchronized (this) { snapshot = new ArrayList<>(backgroundThreads); }
            for (Thread thread : snapshot) {
                try { thread.join(2000); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            System.out.println("[THREAD] Thread joining process completed.");
        }, "Thread-Join-Coordinator");
        joiner.start();
    }

    // tryLock prevents waiting forever if the shared schedule is busy.
    public boolean demonstrateTryLock(Channel channel) {
        if (!channel.tryLockSchedule()) {
            System.out.println("[LOCK] Schedule is busy. Retry later.");
            return false;
        }
        try {
            System.out.println("[LOCK] Safely accessed schedule for " + channel.getName());
            return true;
        } finally {
            channel.unlockSchedule();
        }
    }

    public void testParallelStreams(ScheduleManager scheduleManager) {
        channelManager.getAllChannels().parallelStream()
                .map(scheduleManager::getParallelScheduleSummary)
                .forEach(System.out::println);
    }
}
