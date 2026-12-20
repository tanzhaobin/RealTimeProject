package tvbroadcasting.service;

import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.ChannelStatus;
import tvbroadcasting.model.Programme;

/**
 * Broadcasts one channel in its own thread (Person 3).
 *
 *  - plays the current programme second by second (Thread.sleep + Thread.yield)
 *  - waits while the channel is paused or in an emergency (wait()/notifyAll() in Channel)
 *  - holds the channel on STANDBY when the next programme is scheduled later (e.g. after a delay)
 *  - starts an advertisement thread between programmes and joins it before continuing
 */
public class BroadcastingTask implements Runnable {
    private final Channel channel;
    private final Runnable uiRefresh;
    private final ActivityLog log;
    private volatile Thread worker;
    private volatile boolean completed;

    public BroadcastingTask(Channel channel, Runnable uiRefresh, ActivityLog log) {
        this.channel = channel;
        this.uiRefresh = uiRefresh;
        this.log = log;
    }

    public Thread start() {
        channel.prepareForBroadcast();     // running = true is set before the thread starts
        worker = new Thread(this, "Broadcast-" + channel.getId());
        worker.start();
        return worker;
    }

    public void stop() {
        channel.setRunning(false);
        channel.wakeBroadcastThread();
        Thread thread = worker;
        if (thread != null) thread.interrupt();   // thread influencing: wakes sleep() and join()
    }

    public Thread getWorker() { return worker; }

    @Override
    public void run() {
        log.log("BROADCAST", channel.getName() + ": broadcasting started");
        try {
            while (channel.isRunning()) {
                if (channel.getCurrentProgramme() == null) {
                    if (!beginNextProgramme(false)) break;
                    continue;
                }

                playCurrentProgramme();
                if (!channel.isRunning()) break;

                if (channel.consumeSkipRequest()) {
                    Programme skipped = channel.getCurrentProgramme();
                    channel.skipCurrentProgramme();
                    if (skipped != null) {
                        log.log("BROADCAST", channel.getName() + ": \"" + skipped.getTitle() + "\" skipped after emergency");
                    }
                    if (!beginNextProgramme(true)) break;
                    continue;
                }

                Programme finished = channel.getCurrentProgramme();
                channel.finishCurrentProgramme();
                if (finished != null) {
                    log.log("BROADCAST", channel.getName() + ": \"" + finished.getTitle() + "\" finished");
                }
                if (channel.getNextProgramme() != null) playAdvertisementBreak();
                uiRefresh.run();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            channel.setRunning(false);
            channel.setPhase(completed ? ChannelStatus.COMPLETED : ChannelStatus.STOPPED);
            channel.setCurrentAd(null, 0);
            log.log("BROADCAST", channel.getName() + (completed ? ": all programmes completed" : ": broadcasting stopped"));
            uiRefresh.run();
        }
    }

    /** Counts the remaining time of the current programme down, one second at a time. */
    private void playCurrentProgramme() throws InterruptedException {
        channel.setPhase(ChannelStatus.BROADCASTING);
        while (channel.getRemainingSeconds() > 0 && channel.isRunning()) {
            channel.waitWhileHeld();
            if (!channel.isRunning() || channel.isSkipRequested()) return;
            Thread.sleep(1000);                       // simulate one second of programme
            if (channel.isHeld()) continue;           // an emergency/pause started during this second
            channel.decreaseRemainingTime();
            uiRefresh.run();
            Thread.yield();                           // let the other channel threads run
        }
        channel.waitWhileHeld();                      // an emergency may arrive on the last second
    }

    /**
     * Puts the next programme on air. If it is scheduled in the future (for example after a delay
     * was reported) the channel waits on STANDBY. Returns false when there is nothing left to play.
     */
    private boolean beginNextProgramme(boolean immediate) throws InterruptedException {
        while (channel.isRunning()) {
            channel.waitWhileHeld();
            if (!channel.isRunning()) return false;

            long until = channel.secondsUntilNextProgramme();
            if (until < 0) {
                completed = true;
                return false;
            }
            if (immediate || until == 0) {
                Programme programme = channel.startNextProgramme(immediate);
                if (programme == null) {
                    completed = true;
                    return false;
                }
                channel.setPhase(ChannelStatus.BROADCASTING);
                log.log("BROADCAST", channel.getName() + ": now playing \"" + programme.getTitle() + "\" ("
                        + programme.getDurationSeconds() + "s)");
                uiRefresh.run();
                return true;
            }
            channel.setPhase(ChannelStatus.STANDBY);
            channel.setStandbySeconds((int) until);
            uiRefresh.run();
            Thread.sleep(1000);
        }
        return false;
    }

    /** Advertisement break between two programmes. The advertisement runs in its own thread and is joined. */
    private void playAdvertisementBreak() throws InterruptedException {
        Advertisement ad = channel.takeAdvertisement();
        if (ad == null) return;
        Thread adThread = new Thread(new AdvertisementTask(channel, ad, uiRefresh, log),
                "Advertisement-" + channel.getId());
        adThread.start();
        try {
            adThread.join();                          // next programme waits for the advertisement
        } catch (InterruptedException e) {
            adThread.interrupt();
            throw e;
        }
        channel.setPhase(ChannelStatus.BROADCASTING);
    }
}
