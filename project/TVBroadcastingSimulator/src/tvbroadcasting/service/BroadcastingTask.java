package tvbroadcasting.service;

import javax.swing.SwingUtilities;
import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.Programme;

public class BroadcastingTask implements Runnable {
    private final Channel channel;
    private final Runnable uiRefresh;
    private Thread worker;

    public BroadcastingTask(Channel channel, Runnable uiRefresh) {
        this.channel = channel;
        this.uiRefresh = uiRefresh;
    }

    public Thread start() {
        worker = new Thread(this, "Broadcast-" + channel.getId());
        worker.start();
        return worker;
    }

    public void stop() {
        channel.setRunning(false);
        channel.wakeBroadcastThread();
        if (worker != null) worker.interrupt();
    }

    @Override
    public void run() {
        channel.setRunning(true);
        channel.setStatus("BROADCASTING");
        try {
            while (channel.isRunning()) {
                channel.waitWhileEmergency();
                if (!channel.isRunning()) break;

                if (channel.shouldSkipInterruptedProgramme()) {
                    channel.moveToNextProgramme();
                    channel.finishEmergency(false);
                }

                Programme current = channel.getCurrentProgramme();
                if (current == null) current = channel.moveToNextProgramme();
                if (current == null) {
                    channel.setStatus("COMPLETED");
                    break;
                }

                System.out.println("[BROADCAST] " + channel.getName() + " -> " + current.getTitle());
                while (channel.getRemainingSeconds() > 0 && channel.isRunning()) {
                    channel.waitWhileEmergency();
                    if (!channel.isRunning()) break;
                    if (channel.shouldSkipInterruptedProgramme()) break;
                    Thread.sleep(1000);
                    channel.decreaseRemainingTime();
                    SwingUtilities.invokeLater(uiRefresh);
                    Thread.yield(); // Demonstrates thread influencing.
                }
                if (!channel.isRunning()) break;
                if (channel.shouldSkipInterruptedProgramme()) continue;

                Advertisement ad = channel.takeAdvertisement();
                if (ad != null) {
                    Thread adThread = new Thread(new AdvertisementTask(channel, ad),
                            "Advertisement-" + channel.getId());
                    adThread.start();
                    adThread.join(); // Wait for the advertisement before the next programme.
                    channel.setStatus("BROADCASTING");
                }
                channel.moveToNextProgramme();
                SwingUtilities.invokeLater(uiRefresh);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (!"COMPLETED".equals(channel.getStatus())) channel.setStatus("STOPPED");
            SwingUtilities.invokeLater(uiRefresh);
        }
    }
}
