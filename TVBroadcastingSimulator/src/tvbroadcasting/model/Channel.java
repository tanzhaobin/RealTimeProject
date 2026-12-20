package tvbroadcasting.model;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One TV channel. This class is shared by the broadcasting thread, the advertisement thread,
 * the emergency thread, the timetable adjustment thread and the Swing interface, so every
 * piece of shared state is protected by either:
 *   - dataLock (ReentrantLock)   : programme list, advertisement queue and playback position
 *   - holdMonitor (synchronized) : pause / emergency coordination with wait() and notifyAll()
 *   - volatile fields            : simple flags that are only read by other threads
 */
public class Channel {

    public enum ProgrammeState {
        ON_AIR("ON AIR"), NEXT("NEXT"), UPCOMING("UPCOMING"), DONE("DONE"), SKIPPED("SKIPPED");

        private final String label;
        ProgrammeState(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    private final String id;
    private final String name;

    // ---- shared data guarded by dataLock ----
    private final List<Programme> programmes = new ArrayList<>();
    private final LinkedList<Advertisement> advertisements = new LinkedList<>();
    private final ReentrantLock dataLock = new ReentrantLock();
    private Programme lastStarted;                       // current programme or the last one that aired

    // ---- hold coordination (pause + emergency) ----
    private final Object holdMonitor = new Object();
    private volatile boolean emergencyActive;
    private volatile boolean paused;
    private volatile boolean skipRequested;
    private volatile EmergencyAlert activeAlert;

    // ---- simple state read by the UI ----
    private volatile boolean running;
    private volatile ChannelStatus phase = ChannelStatus.STOPPED;
    private volatile Programme currentProgramme;
    private volatile int remainingSeconds;
    private volatile int standbySeconds;
    private volatile Advertisement currentAd;
    private volatile int adRemainingSeconds;

    private final List<String> airLog = Collections.synchronizedList(new ArrayList<>());

    public Channel(String id, String name) {
        this.id = id;
        this.name = name;
    }

    // ------------------------------------------------------------------ basic getters

    public String getId() { return id; }
    public String getName() { return name; }
    public boolean isRunning() { return running; }
    public boolean isPaused() { return paused; }
    public Programme getCurrentProgramme() { return currentProgramme; }
    public int getRemainingSeconds() { return remainingSeconds; }
    public int getStandbySeconds() { return standbySeconds; }
    public Advertisement getCurrentAd() { return currentAd; }
    public int getAdRemainingSeconds() { return adRemainingSeconds; }
    public EmergencyAlert getActiveAlert() { return activeAlert; }
    public List<String> getAirLog() { synchronized (airLog) { return new ArrayList<>(airLog); } }

    /** The status shown to the administrator. Emergency and pause override the broadcasting phase. */
    public ChannelStatus getStatus() {
        if (emergencyActive) return ChannelStatus.EMERGENCY;
        if (running && paused) return ChannelStatus.PAUSED;
        if (!running && phase != ChannelStatus.COMPLETED) return ChannelStatus.STOPPED;
        return phase;
    }

    public void setPhase(ChannelStatus phase) { this.phase = phase; }
    public void setStandbySeconds(int seconds) { this.standbySeconds = seconds; }

    // ------------------------------------------------------------------ schedule lock (Lock framework)

    public ReentrantLock getScheduleLock() { return dataLock; }
    public void lockSchedule() { dataLock.lock(); }
    public void unlockSchedule() { dataLock.unlock(); }
    public boolean tryLockSchedule() { return dataLock.tryLock(); }
    public boolean tryLockSchedule(long timeout, TimeUnit unit) throws InterruptedException {
        return dataLock.tryLock(timeout, unit);
    }

    // ------------------------------------------------------------------ programme list

    public void addProgramme(Programme programme) {
        dataLock.lock();
        try {
            programmes.add(programme);
            sortProgrammes();
        } finally {
            dataLock.unlock();
        }
    }

    /** The programme that is on air cannot be edited or removed. */
    public boolean isProgrammeLocked(Programme programme) {
        return programme == currentProgramme;
    }

    public boolean removeProgramme(Programme programme) {
        dataLock.lock();
        try {
            if (programme == currentProgramme) return false;
            return programmes.remove(programme);
        } finally {
            dataLock.unlock();
        }
    }

    public boolean updateProgramme(Programme programme, String title, String category, int duration,
                                   LocalDateTime start) {
        dataLock.lock();
        try {
            if (programme == currentProgramme || !programmes.contains(programme)) return false;
            programme.update(title, category, duration, start);
            sortProgrammes();
            return true;
        } finally {
            dataLock.unlock();
        }
    }

    public Programme findProgrammeByTitle(String title) {
        dataLock.lock();
        try {
            for (Programme p : programmes) {
                if (p.getTitle().equalsIgnoreCase(title)) return p;
            }
            return null;
        } finally {
            dataLock.unlock();
        }
    }

    private void sortProgrammes() {
        programmes.sort(Comparator.comparing(Programme::getStartTime));
    }

    /** Copy of the programme list, sorted by start time. */
    public List<Programme> getProgrammesSnapshot() {
        dataLock.lock();
        try { return new ArrayList<>(programmes); }
        finally { dataLock.unlock(); }
    }

    /** The first programme that has not started yet (programmes are sorted by start time). */
    private Programme findNextLocked() {
        LocalDateTime threshold = lastStarted == null ? null : lastStarted.getEndTime();
        for (Programme p : programmes) {
            if (p == currentProgramme || p == lastStarted) continue;
            if (threshold == null || !p.getStartTime().isBefore(threshold)) return p;
        }
        return null;
    }

    public Programme getNextProgramme() {
        dataLock.lock();
        try { return findNextLocked(); }
        finally { dataLock.unlock(); }
    }

    /** Programmes that are still waiting to be broadcast. */
    public List<Programme> getUpcomingProgrammes() {
        dataLock.lock();
        try {
            return upcomingLocked();
        } finally {
            dataLock.unlock();
        }
    }

    private List<Programme> upcomingLocked() {
        List<Programme> upcoming = new ArrayList<>();
        LocalDateTime threshold = lastStarted == null ? null : lastStarted.getEndTime();
        for (Programme p : programmes) {
            if (p == currentProgramme || p == lastStarted) continue;
            if (threshold == null || !p.getStartTime().isBefore(threshold)) upcoming.add(p);
        }
        return upcoming;
    }

    public ProgrammeState getProgrammeState(Programme p) {
        dataLock.lock();
        try {
            if (p == currentProgramme) return ProgrammeState.ON_AIR;
            if (p.isSkipped()) return ProgrammeState.SKIPPED;
            if (lastStarted != null && p.getStartTime().isBefore(lastStarted.getEndTime())) return ProgrammeState.DONE;
            return p == findNextLocked() ? ProgrammeState.NEXT : ProgrammeState.UPCOMING;
        } finally {
            dataLock.unlock();
        }
    }

    /** Earliest time at which a new programme may be scheduled (nothing may be added in the past of the broadcast). */
    public LocalDateTime getEarliestAllowedStart() {
        dataLock.lock();
        try { return lastStarted == null ? null : lastStarted.getEndTime(); }
        finally { dataLock.unlock(); }
    }

    /** Start time that places a new programme directly after the last scheduled one. */
    public LocalDateTime getNextFreeStartTime() {
        dataLock.lock();
        try {
            LocalDateTime latest = null;
            for (Programme p : programmes) {
                LocalDateTime end = p.getEndTime();
                if (latest == null || end.isAfter(latest)) latest = end;
            }
            return latest != null ? latest : now();
        } finally {
            dataLock.unlock();
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now().withNano(0);
    }

    // ------------------------------------------------------------------ broadcasting position

    /** Called by BroadcastingTask.start() before the thread is started. */
    public void prepareForBroadcast() {
        dataLock.lock();
        try {
            if (phase == ChannelStatus.COMPLETED) resetPlaybackLocked();
            if (lastStarted == null) rebaseScheduleToNowLocked();
            paused = false;
            running = true;
            phase = ChannelStatus.BROADCASTING;
        } finally {
            dataLock.unlock();
        }
    }

    public void setRunning(boolean running) {
        this.running = running;
        if (!running) {
            synchronized (holdMonitor) { paused = false; holdMonitor.notifyAll(); }
        }
    }

    private void resetPlaybackLocked() {
        lastStarted = null;
        currentProgramme = null;
        remainingSeconds = 0;
        skipRequested = false;
        for (Programme p : programmes) p.clearSkipped();
        airLog.clear();
    }

    /** First programme of a fresh run starts "now"; the rest keep their relative positions. */
    private void rebaseScheduleToNowLocked() {
        if (programmes.isEmpty()) return;
        long delta = Duration.between(programmes.get(0).getStartTime(), now()).getSeconds();
        if (delta != 0) {
            for (Programme p : programmes) p.shift(delta);
        }
    }

    /** Seconds until the next programme is due, 0 if it is due now, -1 if nothing is left. */
    public long secondsUntilNextProgramme() {
        dataLock.lock();
        try {
            Programme next = findNextLocked();
            if (next == null) return -1;
            return Math.max(0, Duration.between(now(), next.getStartTime()).getSeconds());
        } finally {
            dataLock.unlock();
        }
    }

    /**
     * Puts the next programme on air. If it is late it is moved to "now" (and everything after it);
     * when {@code immediate} is true (after a skip) it is also pulled forward.
     */
    public Programme startNextProgramme(boolean immediate) {
        dataLock.lock();
        try {
            Programme next = findNextLocked();
            if (next == null) return null;
            long delta = Duration.between(next.getStartTime(), now()).getSeconds();
            if (delta > 0 || (immediate && delta < 0)) shiftFromLocked(next, delta);
            lastStarted = next;
            currentProgramme = next;
            remainingSeconds = next.getDurationSeconds();
            airLog.add(next.getTitle());
            return next;
        } finally {
            dataLock.unlock();
        }
    }

    private void shiftFromLocked(Programme first, long deltaSeconds) {
        boolean shifting = false;
        for (Programme p : programmes) {
            if (p == first) shifting = true;
            if (shifting) p.shift(deltaSeconds);
        }
    }

    public void finishCurrentProgramme() {
        dataLock.lock();
        try {
            currentProgramme = null;
            remainingSeconds = 0;
        } finally {
            dataLock.unlock();
        }
    }

    /** Emergency "skip" decision: only the part that was already aired stays in the timetable. */
    public void skipCurrentProgramme() {
        dataLock.lock();
        try {
            Programme current = currentProgramme;
            if (current != null && remainingSeconds > 0) {
                current.markSkipped(current.getDurationSeconds() - remainingSeconds);
            }
            currentProgramme = null;
            remainingSeconds = 0;
        } finally {
            dataLock.unlock();
        }
    }

    /** synchronized (on the channel itself) so countdown updates are atomic. */
    public synchronized void decreaseRemainingTime() {
        if (remainingSeconds > 0) remainingSeconds--;
    }

    // ------------------------------------------------------------------ advertisements (Person 3)

    public void addAdvertisement(Advertisement ad) {
        dataLock.lock();
        try { advertisements.addLast(ad); }
        finally { dataLock.unlock(); }
    }

    /** Takes the next advertisement for a break; multi-play advertisements go back to the end of the queue. */
    public Advertisement takeAdvertisement() {
        dataLock.lock();
        try {
            Advertisement ad = advertisements.pollFirst();
            if (ad == null) return null;
            if (ad.useOnePlay() > 0) advertisements.addLast(ad);
            return ad;
        } finally {
            dataLock.unlock();
        }
    }

    public boolean removeAdvertisement(Advertisement ad) {
        dataLock.lock();
        try { return advertisements.remove(ad); }
        finally { dataLock.unlock(); }
    }

    public List<Advertisement> getAdvertisementSnapshot() {
        dataLock.lock();
        try { return new ArrayList<>(advertisements); }
        finally { dataLock.unlock(); }
    }

    public void setCurrentAd(Advertisement ad, int remainingSeconds) {
        this.currentAd = ad;
        this.adRemainingSeconds = remainingSeconds;
    }

    // ------------------------------------------------------------------ pause / emergency coordination

    public void pause() {
        synchronized (holdMonitor) {
            if (running) paused = true;
        }
    }

    public void resume() {
        synchronized (holdMonitor) {
            paused = false;
            holdMonitor.notifyAll();
        }
    }

    /** Returns false if another emergency is already running on this channel. */
    public boolean beginEmergency(EmergencyAlert alert) {
        synchronized (holdMonitor) {
            if (emergencyActive) return false;
            emergencyActive = true;
            skipRequested = false;
            activeAlert = alert;
            holdMonitor.notifyAll();
            return true;
        }
    }

    public void finishEmergency(boolean skipInterruptedProgramme) {
        synchronized (holdMonitor) {
            skipRequested = skipInterruptedProgramme;
            emergencyActive = false;
            activeAlert = null;
            holdMonitor.notifyAll();
        }
    }

    public boolean isHeld() { return emergencyActive || paused; }
    public boolean isSkipRequested() { return skipRequested; }

    public boolean consumeSkipRequest() {
        synchronized (holdMonitor) {
            boolean value = skipRequested;
            skipRequested = false;
            return value;
        }
    }

    /** Broadcast and advertisement threads wait here while the channel is paused or in an emergency. */
    public void waitWhileHeld() throws InterruptedException {
        synchronized (holdMonitor) {
            while ((emergencyActive || paused) && running) holdMonitor.wait();
        }
    }

    public void wakeBroadcastThread() {
        synchronized (holdMonitor) { holdMonitor.notifyAll(); }
    }

    // ------------------------------------------------------------------ timetable adjustment (Person 4)

    /**
     * Reported delay: every programme that has not started yet is moved later, then any scheduling
     * conflict is removed. Returns a report listing the old and new times.
     */
    public AdjustmentReport addDelayToUpcoming(int delaySeconds, String reason) {
        dataLock.lock();
        try {
            AdjustmentReport report = new AdjustmentReport(name, delaySeconds, reason);
            List<Programme> upcoming = upcomingLocked();
            if (upcoming.isEmpty()) {
                report.setNote("The channel has no programmes waiting.");
                return report;
            }
            List<String> oldTimes = new ArrayList<>();
            for (Programme p : upcoming) oldTimes.add(p.getTimeRange());
            for (Programme p : upcoming) p.addDelay(delaySeconds);
            sortProgrammes();
            int conflicts = resolveConflictsLocked(upcoming);
            report.setConflictsResolved(conflicts);
            for (int i = 0; i < upcoming.size(); i++) {
                Programme p = upcoming.get(i);
                report.addChange(p.getTitle() + ":  " + oldTimes.get(i) + "  ->  " + p.getTimeRange());
            }
            return report;
        } finally {
            dataLock.unlock();
        }
    }

    /** Pushes a programme forward if it would start before the previous one ends. */
    private int resolveConflictsLocked(List<Programme> upcoming) {
        int resolved = 0;
        Programme previous = null;
        for (Programme p : programmes) {
            if (previous != null && upcoming.contains(p) && p.getStartTime().isBefore(previous.getEndTime())) {
                long push = Duration.between(p.getStartTime(), previous.getEndTime()).getSeconds();
                shiftFromLocked(p, push);
                resolved++;
            }
            previous = p;
        }
        return resolved;
    }

    @Override
    public String toString() { return name; }
}
