package tvbroadcasting.service;

import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;

public class AdvertisementTask implements Runnable {
    private final Channel channel;
    private final Advertisement advertisement;

    public AdvertisementTask(Channel channel, Advertisement advertisement) {
        this.channel = channel;
        this.advertisement = advertisement;
    }

    @Override
    public void run() {
        channel.setStatus("ADVERTISEMENT");
        System.out.println("[ADVERTISEMENT] " + channel.getName() + ": " + advertisement.getTitle());
        try {
            for (int seconds = advertisement.getDurationSeconds(); seconds > 0; seconds--) {
                if (!channel.isRunning()) return;
                Thread.sleep(1000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
