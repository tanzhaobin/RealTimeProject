package tvbroadcasting.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.locks.ReentrantLock;

public class Channel {
    private final String id;
    private final String name;
    private final List<Programme> programmes = new ArrayList<>();
    private final Queue<Advertisement> advertisements = new ArrayDeque<>();
    private final ReentrantLock dataLock = new ReentrantLock();

    // Used by the broadcast thread to pause safely during an emergency.
    private final Object emergencyMonitor = new Object();
    private volatile boolean running;
    private volatile boolean emergencyActive;
    private volatile boolean skipInterruptedProgramme;
    private volatile String status = "STOPPED";
    private volatile Programme currentProgramme;
    private volatile int remainingSeconds;
    private volatile int currentIndex = -1;

    public Channel(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getStatus() { return status; }
    public Programme getCurrentProgramme() { return currentProgramme; }
    public int getRemainingSeconds() { return remainingSeconds; }
    public boolean isRunning() { return running; }

    public void setRunning(boolean running) { this.running = running; }
    public void setStatus(String status) { this.status = status; }

    public void addProgramme(Programme programme) {
        dataLock.lock();
        try {
            programmes.add(programme);
            programmes.sort(Comparator.comparingLong(Programme::getScheduleOrder));
        } finally {
            dataLock.unlock();
        }
    }

    public boolean updateProgramme(String oldTitle, String newTitle, String category, int duration) {
        dataLock.lock();
        try {
            for (int i = 0; i < programmes.size(); i++) {
                Programme old = programmes.get(i);
                if (old.getTitle().equalsIgnoreCase(oldTitle)) {
                    programmes.set(i, new Programme(newTitle, category, duration));
                    programmes.sort(Comparator.comparingLong(Programme::getScheduleOrder));
                    return true;
                }
            }
            return false;
        } finally {
            dataLock.unlock();
        }
    }

    public boolean deleteProgramme(String title) {
        dataLock.lock();
        try {
            return programmes.removeIf(p -> p.getTitle().equalsIgnoreCase(title));
        } finally {
            dataLock.unlock();
        }
    }

    public List<Programme> getProgrammesSnapshot() {
        dataLock.lock();
        try { return new ArrayList<>(programmes); }
        finally { dataLock.unlock(); }
    }

    public Programme getNextProgramme() {
        dataLock.lock();
        try {
            int next = currentIndex + 1;
            return next >= 0 && next < programmes.size() ? programmes.get(next) : null;
        } finally {
            dataLock.unlock();
        }
    }

    public Programme moveToNextProgramme() {
        dataLock.lock();
        try {
            currentIndex++;
            if (currentIndex >= programmes.size()) {
                currentProgramme = null;
                remainingSeconds = 0;
                return null;
            }
            currentProgramme = programmes.get(currentIndex);
            remainingSeconds = currentProgramme.getDurationSeconds();
            return currentProgramme;
        } finally {
            dataLock.unlock();
        }
    }

    public void decreaseRemainingTime() {
        synchronized (this) {
            if (remainingSeconds > 0) remainingSeconds--;
        }
    }

    public void addAdvertisement(Advertisement ad) {
        dataLock.lock();
        try { advertisements.offer(ad); }
        finally { dataLock.unlock(); }
    }

    public Advertisement takeAdvertisement() {
        dataLock.lock();
        try { return advertisements.poll(); }
        finally { dataLock.unlock(); }
    }

    public void beginEmergency() {
        synchronized (emergencyMonitor) {
            emergencyActive = true;
            skipInterruptedProgramme = false;
            status = "EMERGENCY";
            emergencyMonitor.notifyAll();
        }
    }

    public void finishEmergency(boolean skip) {
        synchronized (emergencyMonitor) {
            skipInterruptedProgramme = skip;
            emergencyActive = false;
            status = running ? "BROADCASTING" : "STOPPED";
            emergencyMonitor.notifyAll();
        }
    }

    public boolean shouldSkipInterruptedProgramme() { return skipInterruptedProgramme; }

    public void waitWhileEmergency() throws InterruptedException {
        synchronized (emergencyMonitor) {
            while (emergencyActive && running) emergencyMonitor.wait();
        }
    }

    public void wakeBroadcastThread() {
        synchronized (emergencyMonitor) { emergencyMonitor.notifyAll(); }
    }

    public void addDelayToUpcoming(int delaySeconds) {
        dataLock.lock();
        try {
            // The delay is recorded on programmes after the current programme.
            for (int i = Math.max(0, currentIndex + 1); i < programmes.size(); i++) {
                programmes.get(i).addDelay(delaySeconds);
            }
            programmes.sort(Comparator.comparingLong(Programme::getScheduleOrder));
        } finally {
            dataLock.unlock();
        }
    }

    public boolean tryLockSchedule() {
        return dataLock.tryLock();
    }

    public void unlockSchedule() {
        dataLock.unlock();
    }
}
