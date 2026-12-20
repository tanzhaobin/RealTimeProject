package tvbroadcasting;

import java.time.LocalDateTime;
import javax.swing.SwingUtilities;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.service.ActivityLog;
import tvbroadcasting.service.ThreadController;
import tvbroadcasting.ui.MainFrame;
import tvbroadcasting.ui.Theme;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            ChannelManager channelManager = new ChannelManager();
            ScheduleManager scheduleManager = new ScheduleManager();
            createSampleData(channelManager, scheduleManager);

            ActivityLog log = new ActivityLog();
            ThreadController threadController = new ThreadController(channelManager, log);
            MainFrame frame = new MainFrame(channelManager, scheduleManager, threadController);
            threadController.setUiRefresh(frame::refreshAll);
            frame.setVisible(true);
            log.log("SYSTEM", "Application ready. Press Start All to begin broadcasting.");
        });
    }

    private static void createSampleData(ChannelManager channels, ScheduleManager schedules) {
        Channel news = channels.createChannel("UUM News");
        Channel movies = channels.createChannel("Movie Plus");
        Channel sports = channels.createChannel("Sports Live");

        add(schedules, news, "Morning News", "News", 20);
        add(schedules, news, "Weather Update", "Information", 15);
        add(schedules, news, "Daily Report", "News", 20);

        add(schedules, movies, "Adventure Movie", "Movie", 30);
        add(schedules, movies, "Movie Review", "Entertainment", 15);

        add(schedules, sports, "Football Live", "Sports", 30);
        add(schedules, sports, "Sports Highlights", "Sports", 20);

        news.addAdvertisement(new Advertisement("UUM Open Day", 5, 2));
        movies.addAdvertisement(new Advertisement("Snack Advertisement", 5));
        sports.addAdvertisement(new Advertisement("Sports Store", 5, 2));
    }

    private static void add(ScheduleManager schedules, Channel channel, String title, String category, int seconds) {
        String error = schedules.addProgramme(channel, title, category, seconds);
        if (error != null) throw new IllegalStateException(error);
    }
}
