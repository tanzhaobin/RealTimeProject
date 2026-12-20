package tvbroadcasting.service;

import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.ChannelStatus;

/**
 * Plays one advertisement in its own thread (Person 3).
 * BroadcastingTask joins this thread, so the next programme cannot start before the advertisement ends.
 */
public class AdvertisementTask implements Runnable {
    private final Channel channel;
    private final Advertisement advertisement;
    private final Runnable uiRefresh;
    private final ActivityLog log;

    public AdvertisementTask(Channel channel, Advertisement advertisement, Runnable uiRefresh, ActivityLog log) {
        this.channel = channel;
        this.advertisement = advertisement;
        this.uiRefresh = uiRefresh;
        this.log = log;
    }

    @Override
    public void run() {
        int remaining = advertisement.getDurationSeconds();
        channel.setPhase(ChannelStatus.ADVERTISEMENT);
        channel.setCurrentAd(advertisement, remaining);
        log.log("ADS", channel.getName() + ": advertisement \"" + advertisement.getTitle()
                + "\" started (" + remaining + "s)");
        uiRefresh.run();
        try {
            while (remaining > 0 && channel.isRunning()) {
                channel.waitWhileHeld();          // an emergency pauses the advertisement too
                if (!channel.isRunning()) break;
                Thread.sleep(1000);
                if (channel.isHeld()) continue;
                remaining--;
                channel.setCurrentAd(advertisement, remaining);
                uiRefresh.run();
            }
            if (remaining == 0) {
                log.log("ADS", channel.getName() + ": advertisement \"" + advertisement.getTitle() + "\" finished");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            channel.setCurrentAd(null, 0);
            uiRefresh.run();
        }
    }
}
