package tvbroadcasting;

import javax.swing.SwingUtilities;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.service.ThreadController;
import tvbroadcasting.ui.MainFrame;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ChannelManager channelManager = new ChannelManager();
            ScheduleManager scheduleManager = new ScheduleManager();
            createSampleData(channelManager, scheduleManager);

            ThreadController threadController = new ThreadController(channelManager);
            MainFrame frame = new MainFrame(channelManager, scheduleManager, threadController);
            threadController.setUiRefresh(frame::refreshAll);
            frame.setVisible(true);
        });
    }

    private static void createSampleData(ChannelManager channels, ScheduleManager schedules) {
        var news = channels.createChannel("CH1", "UUM News");
        var movies = channels.createChannel("CH2", "Movie Plus");
        var sports = channels.createChannel("CH3", "Sports Live");

        schedules.addProgramme(news, "Morning News", "News", 20);
        schedules.addProgramme(news, "Weather Update", "Information", 15);
        schedules.addProgramme(news, "Daily Report", "News", 20);

        schedules.addProgramme(movies, "Adventure Movie", "Movie", 30);
        schedules.addProgramme(movies, "Movie Review", "Entertainment", 15);

        schedules.addProgramme(sports, "Football Live", "Sports", 30);
        schedules.addProgramme(sports, "Sports Highlights", "Sports", 20);

        news.addAdvertisement(new tvbroadcasting.model.Advertisement("UUM Open Day", 5));
        movies.addAdvertisement(new tvbroadcasting.model.Advertisement("Snack Advertisement", 5));
        sports.addAdvertisement(new tvbroadcasting.model.Advertisement("Sports Store", 5));
    }
}
