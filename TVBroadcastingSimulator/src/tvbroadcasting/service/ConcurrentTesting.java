package tvbroadcasting.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.AdjustmentReport;
import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.ChannelStatus;
import tvbroadcasting.model.EmergencyAlert;
import tvbroadcasting.model.Programme;

/**
 * Automated concurrency tests (Person 5). Each test builds its own temporary channels,
 * so the tests never touch the channels shown on the dashboard.
 *
 * Run from the interface (Concurrency Lab tab) or from the command line:
 *     java -cp out tvbroadcasting.service.ConcurrentTesting
 */
public class ConcurrentTesting {
    private final Consumer<String> out;
    private final ScheduleManager scheduleManager = new ScheduleManager();
    private final ConcurrencyManager concurrency = new ConcurrencyManager();
    private final ActivityLog quietLog = new ActivityLog();
    private final Runnable noRefresh = () -> {};
    private int passed;
    private int failed;

    public ConcurrentTesting(Consumer<String> out) {
        this.out = out;
        quietLog.setConsoleEcho(false);
    }

    public static void main(String[] args) {
        ConcurrentTesting tests = new ConcurrentTesting(System.out::println);
        tests.runAll();
    }

    public int getPassed() { return passed; }
    public int getFailed() { return failed; }

    public void runAll() {
        passed = 0;
        failed = 0;
        testMultipleChannels();
        testEmergencyInterruption();
        testTimetableAdjustmentWhileBroadcasting();
        testSynchronization();
        testLockFramework();
        testDeadlockPrevention();
        testStarvationPrevention();
        testParallelStreams();
        out.accept("");
        out.accept("==== SUMMARY: " + passed + " checks passed, " + failed + " failed ====");
    }

    // ================================================================== 1. multiple channels

    public void testMultipleChannels() {
        header("TEST 1 - Three channels broadcasting at the same time (Thread, Runnable, join)");
        Channel a = buildChannel("T1", "Test News", 2, 2, 2);
        Channel b = buildChannel("T2", "Test Movies", 2, 2, 2);
        Channel c = buildChannel("T3", "Test Sports", 2, 2, 2);
        for (Channel channel : Arrays.asList(a, b, c)) channel.addAdvertisement(new Advertisement("Test Ad", 1));

        long begin = System.currentTimeMillis();
        List<Thread> threads = new ArrayList<>();
        for (Channel channel : Arrays.asList(a, b, c)) {
            Thread worker = new BroadcastingTask(channel, noRefresh, quietLog).start();
            threads.add(worker);
            out.accept("  started thread " + worker.getName());
        }
        List<Thread> alive = concurrency.joinAll(threads, 30_000);   // thread joining
        long seconds = (System.currentTimeMillis() - begin) / 1000;

        check("all broadcasting threads finished (joined)", alive.isEmpty(), alive.size() + " still running");
        for (Channel channel : Arrays.asList(a, b, c)) {
            List<String> expected = Arrays.asList("Programme 1", "Programme 2", "Programme 3");
            check(channel.getName() + " aired its programmes in order, once each",
                    channel.getAirLog().equals(expected), channel.getAirLog().toString());
            check(channel.getName() + " status is COMPLETED", channel.getStatus() == ChannelStatus.COMPLETED,
                    channel.getStatus().getLabel());
        }
        check("channels ran in parallel (" + seconds + "s instead of about 21s one after another)", seconds < 15,
                seconds + "s");
    }

    // ================================================================== 2. emergency

    public void testEmergencyInterruption() {
        header("TEST 2 - Emergency interruption during broadcasting (wait/notifyAll, resume and skip)");

        // ---- resume ----
        Channel resume = buildChannel("T4", "Resume Test", 8, 3);
        Thread worker = new BroadcastingTask(resume, noRefresh, quietLog).start();
        sleep(2500);
        int before = resume.getRemainingSeconds();
        EmergencyAlert alert = new EmergencyAlert(EmergencyAlert.Type.SEVERE_WEATHER, EmergencyAlert.Severity.CRITICAL,
                "Test warning", 3, resume.getName());
        Thread emergency = new Thread(new EmergencyTask(Arrays.asList(resume), alert,
                (al, ch) -> EmergencyDecisionHandler.Decision.RESUME, noRefresh, quietLog), "Test-Emergency");
        emergency.start();
        sleep(1200);
        int during1 = resume.getRemainingSeconds();
        sleep(1500);
        int during2 = resume.getRemainingSeconds();
        check("channel status is EMERGENCY while the announcement is on air",
                resume.getStatus() == ChannelStatus.EMERGENCY, resume.getStatus().getLabel());
        check("programme countdown is frozen during the emergency", during1 == during2,
                "remaining " + during1 + " -> " + during2);
        joinQuietly(emergency, 10_000);                               // thread joining
        check("emergency thread joined", !emergency.isAlive(), "");
        sleep(2500);
        check("programme resumed from where it stopped (" + before + "s left before, " + resume.getRemainingSeconds()
                + "s now)", resume.getRemainingSeconds() < before && resume.getRemainingSeconds() > 0
                || resume.getCurrentProgramme() != null && !resume.getCurrentProgramme().getTitle().equals("Programme 1"),
                "remaining " + resume.getRemainingSeconds());
        new BroadcastingTaskStopper(resume, worker).stopAndJoin();

        // ---- skip ----
        Channel skip = buildChannel("T5", "Skip Test", 8, 3);
        Thread skipWorker = new BroadcastingTask(skip, noRefresh, quietLog).start();
        sleep(2500);
        EmergencyAlert alert2 = new EmergencyAlert(EmergencyAlert.Type.FIRE, EmergencyAlert.Severity.WARNING,
                "Test fire alert", 1, skip.getName());
        Thread emergency2 = new Thread(new EmergencyTask(Arrays.asList(skip), alert2,
                (al, ch) -> EmergencyDecisionHandler.Decision.SKIP, noRefresh, quietLog), "Test-Emergency-2");
        emergency2.start();
        joinQuietly(emergency2, 10_000);
        sleep(1500);
        Programme current = skip.getCurrentProgramme();
        check("after SKIP the channel continues with the next programme",
                current != null && current.getTitle().equals("Programme 2"),
                current == null ? "no programme" : current.getTitle());
        Programme first = skip.getProgrammesSnapshot().get(0);
        check("interrupted programme is marked SKIPPED in the timetable",
                skip.getProgrammeState(first) == Channel.ProgrammeState.SKIPPED,
                skip.getProgrammeState(first).getLabel());
        check("no overlapping programmes after skip", scheduleManager.findOverlaps(skip).isEmpty(), "");
        new BroadcastingTaskStopper(skip, skipWorker).stopAndJoin();
    }

    // ================================================================== 3. timetable adjustment

    public void testTimetableAdjustmentWhileBroadcasting() {
        header("TEST 3 - Timetable adjustment while other channels keep broadcasting");
        Channel a = buildChannel("T6", "Adjust Test", 5, 3, 3);
        Channel b = buildChannel("T7", "Other Channel", 5, 3);
        Thread workerA = new BroadcastingTask(a, noRefresh, quietLog).start();
        Thread workerB = new BroadcastingTask(b, noRefresh, quietLog).start();
        sleep(1500);

        LocalDateTime bNextBefore = b.getNextProgramme().getStartTime();
        List<Programme> aUpcoming = a.getUpcomingProgrammes();
        LocalDateTime a2Before = aUpcoming.get(0).getStartTime();
        LocalDateTime a3Before = aUpcoming.get(1).getStartTime();

        final AdjustmentReport[] holder = new AdjustmentReport[1];
        Thread adjust = new Thread(new TimetableAdjustmentTask(a, 5, "Live overrun", concurrency, noRefresh, quietLog,
                r -> holder[0] = r), "Test-Adjustment");
        adjust.start();
        joinQuietly(adjust, 10_000);

        check("adjustment thread joined", !adjust.isAlive(), "");
        check("adjustment succeeded and moved 2 upcoming programmes",
                holder[0] != null && holder[0].isSuccess() && holder[0].getAffectedCount() == 2,
                holder[0] == null ? "no report" : holder[0].getSummary());
        check("upcoming programmes moved 5 seconds later",
                aUpcoming.get(0).getStartTime().equals(a2Before.plusSeconds(5))
                        && aUpcoming.get(1).getStartTime().equals(a3Before.plusSeconds(5)), "");
        check("other channel's timetable was not changed", b.getNextProgramme().getStartTime().equals(bNextBefore), "");
        check("no scheduling conflicts after adjustment", scheduleManager.findOverlaps(a).isEmpty(), "");

        boolean sawStandby = false;
        for (int i = 0; i < 80 && !sawStandby; i++) {
            sawStandby = a.getStatus() == ChannelStatus.STANDBY;
            sleep(100);
        }
        check("channel waits on STANDBY until the delayed programme is due", sawStandby, a.getStatus().getLabel());
        check("other channel kept broadcasting during the adjustment",
                b.getStatus() != ChannelStatus.STOPPED, b.getStatus().getLabel());
        new BroadcastingTaskStopper(a, workerA).stopAndJoin();
        new BroadcastingTaskStopper(b, workerB).stopAndJoin();
    }

    // ================================================================== 4. synchronization

    private int unsafeCounter;
    private int synchronizedCounter;

    private synchronized void incrementSynchronized() { synchronizedCounter++; }

    public void testSynchronization() {
        header("TEST 4 - Two threads changing the same data (synchronized, AtomicInteger, Lock)");
        final int perThread = 200_000;
        unsafeCounter = 0;
        synchronizedCounter = 0;
        AtomicInteger atomic = new AtomicInteger();

        Runnable work = () -> {
            for (int i = 0; i < perThread; i++) {
                unsafeCounter++;                 // NOT protected: lost updates are possible
                incrementSynchronized();         // protected by synchronized
                atomic.incrementAndGet();        // protected by an atomic variable
            }
        };
        Thread t1 = new Thread(work, "Writer-1");
        Thread t2 = new Thread(work, "Writer-2");
        t1.start();
        t2.start();
        joinQuietly(t1, 20_000);
        joinQuietly(t2, 20_000);

        int expected = perThread * 2;
        out.accept("  unprotected counter : " + unsafeCounter + " of " + expected
                + (unsafeCounter == expected ? " (no race happened this run)" : "  <- updates were lost (race condition)"));
        check("synchronized counter is correct", synchronizedCounter == expected, synchronizedCounter + "");
        check("AtomicInteger counter is correct", atomic.get() == expected, atomic.get() + "");

        Channel channel = new Channel("T8", "Shared Channel");
        Runnable adder = () -> {
            for (int i = 0; i < 1000; i++) channel.addAdvertisement(new Advertisement("Ad", 1));
        };
        Thread a1 = new Thread(adder);
        Thread a2 = new Thread(adder);
        a1.start();
        a2.start();
        joinQuietly(a1, 10_000);
        joinQuietly(a2, 10_000);
        check("two threads added 2000 advertisements to one channel with no loss (ReentrantLock)",
                channel.getAdvertisementSnapshot().size() == 2000, channel.getAdvertisementSnapshot().size() + "");
    }

    // ================================================================== 5. Lock framework

    public void testLockFramework() {
        header("TEST 5 - ReentrantLock and tryLock() (no waiting forever)");
        Channel channel = new Channel("T9", "Lock Test");
        CountDownLatch holding = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            channel.lockSchedule();
            try {
                holding.countDown();
                sleep(1200);
            } finally {
                channel.unlockSchedule();
            }
        }, "Lock-Holder");
        holder.start();
        awaitQuietly(holding);

        long start = System.nanoTime();
        boolean immediate = channel.tryLockSchedule();
        long micros = (System.nanoTime() - start) / 1000;
        if (immediate) channel.unlockSchedule();
        check("tryLock() returns false at once while another thread holds the lock (" + micros + " microseconds)",
                !immediate, "");

        Optional<String> timedOut = concurrency.withChannelLock(channel, 200, () -> "done");
        check("lock request with a 200 ms limit gives up instead of blocking forever", timedOut.isEmpty(), "");

        Optional<String> succeeded = concurrency.withChannelLock(channel, 3000, () -> "done");
        check("lock request succeeds once the holder releases the lock", succeeded.isPresent(), "");
        joinQuietly(holder, 5000);
        out.accept("  " + concurrency.getStatistics());
    }

    // ================================================================== 6. deadlock

    public void testDeadlockPrevention() {
        header("TEST 6 - Deadlock: the problem and how the system prevents it");
        Channel a = new Channel("A", "Channel A");
        Channel b = new Channel("B", "Channel B");

        // ---- the hazard: opposite lock order ----
        CountDownLatch bothHold = new CountDownLatch(2);
        boolean[] gotSecond = new boolean[2];
        Runnable first = () -> gotSecond[0] = lockCrossed(a, b, bothHold);
        Runnable second = () -> gotSecond[1] = lockCrossed(b, a, bothHold);
        Thread t1 = new Thread(first, "Crossing-1");
        Thread t2 = new Thread(second, "Crossing-2");
        t1.start();
        t2.start();
        joinQuietly(t1, 10_000);
        joinQuietly(t2, 10_000);
        out.accept("  Thread 1 holds A and wants B, thread 2 holds B and wants A -> circular wait.");
        out.accept("  Result: thread 1 " + (gotSecond[0] ? "got B after the other backed off" : "timed out and backed off")
                + "; thread 2 " + (gotSecond[1] ? "got A after the other backed off" : "timed out and backed off"));
        check("with plain lock() both threads would freeze forever; tryLock(timeout) broke the circular wait"
                        + " (at least one thread backed off, both threads finished)",
                (!gotSecond[0] || !gotSecond[1]) && !t1.isAlive() && !t2.isAlive(), "");

        // ---- the prevention: fixed lock order ----
        AtomicInteger completed = new AtomicInteger();
        Runnable ab = () -> repeatOrdered(Arrays.asList(a, b), completed);
        Runnable ba = () -> repeatOrdered(Arrays.asList(b, a), completed);
        Thread o1 = new Thread(ab, "Ordered-1");
        Thread o2 = new Thread(ba, "Ordered-2");
        o1.start();
        o2.start();
        joinQuietly(o1, 15_000);
        joinQuietly(o2, 15_000);
        check("2000 operations asking for the same two locks in opposite order all completed (ordered locking)",
                completed.get() == 2000 && !o1.isAlive() && !o2.isAlive(), completed.get() + " completed");
    }

    private boolean lockCrossed(Channel mine, Channel other, CountDownLatch bothHold) {
        mine.lockSchedule();
        try {
            bothHold.countDown();
            awaitQuietly(bothHold);
            try {
                if (other.tryLockSchedule(600, TimeUnit.MILLISECONDS)) {
                    other.unlockSchedule();
                    return true;
                }
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        } finally {
            mine.unlockSchedule();
        }
    }

    private void repeatOrdered(List<Channel> channels, AtomicInteger completed) {
        for (int i = 0; i < 1000; i++) {
            if (concurrency.withOrderedLocks(channels, 3000, completed::incrementAndGet)) continue;
            return;
        }
    }

    // ================================================================== 7. starvation

    public void testStarvationPrevention() {
        header("TEST 7 - Starvation: unfair lock compared with a fair lock");
        int[] unfair = contend(new ReentrantLock(false));
        int[] fair = contend(concurrency.createFairLock());
        out.accept("  unfair lock, lock acquisitions per thread: " + Arrays.toString(unfair));
        out.accept("  fair lock,   lock acquisitions per thread: " + Arrays.toString(fair));
        check("with a fair lock every thread kept getting the lock (none starved)",
                Arrays.stream(fair).min().orElse(0) > 0, Arrays.toString(fair));
        int fairMin = Arrays.stream(fair).min().orElse(0);
        int fairMax = Arrays.stream(fair).max().orElse(1);
        out.accept("  fairness (smallest share / largest share): " + String.format("%.2f", fairMin / (double) Math.max(1, fairMax))
                + " for the fair lock; the unfair lock result depends on the operating system scheduler.");
    }

    private int[] contend(ReentrantLock lock) {
        final int threads = 4;
        int[] counts = new int[threads];
        long end = System.currentTimeMillis() + 1500;
        List<Thread> list = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int index = i;
            Thread thread = new Thread(() -> {
                while (System.currentTimeMillis() < end) {
                    lock.lock();
                    try {
                        counts[index]++;
                        LockSupport.parkNanos(300_000);
                    } finally {
                        lock.unlock();
                    }
                }
            }, "Contender-" + i);
            list.add(thread);
        }
        list.forEach(Thread::start);
        concurrency.joinAll(list, 10_000);
        return counts;
    }

    // ================================================================== 8. parallel streams

    public void testParallelStreams() {
        header("TEST 8 - Parallel streams: reduction, merging and performance");
        final int size = 400_000;
        LocalDateTime base = LocalDateTime.now().withNano(0);
        List<Programme> data = new ArrayList<>(size);
        String[] categories = {"News", "Movie", "Sports", "Kids", "Drama"};
        for (int i = 0; i < size; i++) {
            data.add(new Programme("P" + i, categories[i % categories.length], 10 + (i % 7), base.plusSeconds(i * 20L)));
        }
        out.accept("  data set: " + size + " programmes, " + Runtime.getRuntime().availableProcessors() + " CPU core(s)");

        // warm-up so the JIT compiler does not distort the first measurement
        scheduleManager.totalDuration(data, false);
        scheduleManager.totalDuration(data, true);

        long t0 = System.nanoTime();
        int seqTotal = scheduleManager.totalDuration(data, false);
        long seqMs = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        int parTotal = scheduleManager.totalDuration(data, true);
        long parMs = (System.nanoTime() - t0) / 1_000_000;
        check("reduction: parallel total equals sequential total (" + parTotal + " s)", seqTotal == parTotal,
                seqTotal + " vs " + parTotal);
        out.accept("  reduction (sum of durations): sequential " + seqMs + " ms, parallel " + parMs + " ms");

        t0 = System.nanoTime();
        var seqGroups = scheduleManager.getCategoryDurations(data, false);
        long seqGroupMs = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        var parGroups = scheduleManager.getCategoryDurations(data, true);
        long parGroupMs = (System.nanoTime() - t0) / 1_000_000;
        check("merging: category totals identical for sequential and parallel", seqGroups.equals(parGroups),
                seqGroups + " vs " + parGroups);
        out.accept("  grouping by category: sequential " + seqGroupMs + " ms, parallel " + parGroupMs + " ms");

        t0 = System.nanoTime();
        List<String> overlaps = scheduleManager.findOverlaps(data);
        long overlapMs = (System.nanoTime() - t0) / 1_000_000;
        check("pipeline: parallel overlap validation found no conflicts in a clean timetable", overlaps.isEmpty(),
                overlaps.size() + " found");
        out.accept("  overlap validation (parallel pipeline): " + overlapMs + " ms");
        out.accept("  Note: parallel streams only pay off when there is enough work per element;"
                + " for small timetables the sequential version is just as fast.");
    }

    // ================================================================== helpers

    private Channel buildChannel(String id, String name, int... durations) {
        Channel channel = new Channel(id, name);
        for (int i = 0; i < durations.length; i++) {
            String error = scheduleManager.addProgramme(channel, "Programme " + (i + 1), "Test", durations[i]);
            if (error != null) throw new IllegalStateException(error);
        }
        return channel;
    }

    private void header(String text) {
        out.accept("");
        out.accept("---- " + text + " ----");
    }

    private void check(String description, boolean condition, String detail) {
        if (condition) {
            passed++;
            out.accept("  [PASS] " + description);
        } else {
            failed++;
            out.accept("  [FAIL] " + description + (detail == null || detail.isEmpty() ? "" : "  (" + detail + ")"));
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void joinQuietly(Thread thread, long millis) {
        try {
            thread.join(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Stops a test channel's broadcast thread and waits for it to end. */
    private static final class BroadcastingTaskStopper {
        private final Channel channel;
        private final Thread worker;

        BroadcastingTaskStopper(Channel channel, Thread worker) {
            this.channel = channel;
            this.worker = worker;
        }

        void stopAndJoin() {
            channel.setRunning(false);
            channel.wakeBroadcastThread();
            worker.interrupt();
            joinQuietly(worker, 5000);
        }
    }
}
