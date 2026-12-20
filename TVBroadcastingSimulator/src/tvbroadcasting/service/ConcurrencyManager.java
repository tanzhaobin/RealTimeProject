package tvbroadcasting.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import tvbroadcasting.model.Channel;

/**
 * Shared concurrency helpers (Person 5).
 *
 * Deadlock prevention : when several channel locks are needed they are always taken in the same
 *                       order (sorted by channel id) and with a time limit (tryLock).
 * Starvation prevention: waiting is always bounded; callers get a clear "busy" result instead of
 *                       blocking forever, and fair locks are available for contended resources.
 */
public class ConcurrencyManager {
    private final AtomicInteger locksAcquired = new AtomicInteger();
    private final AtomicInteger lockTimeouts = new AtomicInteger();
    private final AtomicInteger orderedAcquisitions = new AtomicInteger();

    /** Runs the action while holding one channel's schedule lock. Empty result = the lock was busy. */
    public <T> Optional<T> withChannelLock(Channel channel, long timeoutMillis, Supplier<T> action) {
        try {
            if (!channel.tryLockSchedule(timeoutMillis, TimeUnit.MILLISECONDS)) {
                lockTimeouts.incrementAndGet();
                return Optional.empty();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
        locksAcquired.incrementAndGet();
        try {
            return Optional.ofNullable(action.get());
        } finally {
            channel.unlockSchedule();
        }
    }

    /**
     * Runs the action while holding the locks of several channels. Locks are taken in id order,
     * so two threads asking for the same channels in a different order cannot deadlock.
     * If any lock cannot be obtained in time, everything that was taken is released again.
     */
    public boolean withOrderedLocks(Collection<Channel> channels, long timeoutMillis, Runnable action) {
        List<Channel> ordered = new ArrayList<>(channels);
        ordered.sort(Comparator.comparing(Channel::getId));
        List<ReentrantLock> held = new ArrayList<>();
        try {
            for (Channel channel : ordered) {
                ReentrantLock lock = channel.getScheduleLock();
                if (!lock.tryLock(timeoutMillis, TimeUnit.MILLISECONDS)) {
                    lockTimeouts.incrementAndGet();
                    return false;
                }
                held.add(lock);
                locksAcquired.incrementAndGet();
            }
            orderedAcquisitions.incrementAndGet();
            action.run();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            for (int i = held.size() - 1; i >= 0; i--) held.get(i).unlock();
        }
    }

    /** A fair lock hands the lock to the longest-waiting thread, so no thread starves. */
    public ReentrantLock createFairLock() { return new ReentrantLock(true); }

    /**
     * Thread joining helper: waits for each thread (at most timeoutMillis in total) and returns
     * the threads that are still alive.
     */
    public List<Thread> joinAll(Collection<Thread> threads, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        List<Thread> stillRunning = new ArrayList<>();
        for (Thread thread : threads) {
            long left = deadline - System.currentTimeMillis();
            try {
                if (left > 0) thread.join(left);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            if (thread.isAlive()) stillRunning.add(thread);
        }
        return stillRunning;
    }

    public int getLocksAcquired() { return locksAcquired.get(); }
    public int getLockTimeouts() { return lockTimeouts.get(); }
    public int getOrderedAcquisitions() { return orderedAcquisitions.get(); }

    public String getStatistics() {
        return "locks acquired: " + locksAcquired.get() + ", timeouts: " + lockTimeouts.get()
                + ", ordered multi-channel operations: " + orderedAcquisitions.get();
    }
}
