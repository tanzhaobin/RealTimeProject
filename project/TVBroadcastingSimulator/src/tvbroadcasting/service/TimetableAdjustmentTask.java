package tvbroadcasting.service;

import tvbroadcasting.model.Channel;

public class TimetableAdjustmentTask implements Runnable {
    private final Channel channel;
    private final int delaySeconds;
    private final Runnable uiRefresh;

    public TimetableAdjustmentTask(Channel channel, int delaySeconds, Runnable uiRefresh) {
        this.channel = channel;
        this.delaySeconds = delaySeconds;
        this.uiRefresh = uiRefresh;
    }

    @Override
    public void run() {
        channel.addDelayToUpcoming(delaySeconds);
        System.out.println("[SCHEDULE] " + channel.getName()
                + " upcoming timetable adjusted by " + delaySeconds + " seconds.");
        uiRefresh.run();
    }
}
