package tvbroadcasting.manager;

import java.util.List;
import java.util.stream.Collectors;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.Programme;

public class ScheduleManager {
    public String addProgramme(Channel channel, String title, String category, int duration) {
        if (channel.getProgrammesSnapshot().stream()
                .anyMatch(p -> p.getTitle().equalsIgnoreCase(title))) {
            return "A programme with this title already exists on this channel.";
        }
        channel.addProgramme(new Programme(title, category, duration));
        return null;
    }

    public boolean updateProgramme(Channel channel, String oldTitle, String newTitle,
                                    String category, int duration) {
        return channel.updateProgramme(oldTitle, newTitle, category, duration);
    }

    public boolean deleteProgramme(Channel channel, String title) {
        return channel.deleteProgramme(title);
    }

    // Parallel stream pipeline: source -> filter -> map -> sorted -> collect.
    public List<String> getProgrammeTitlesParallel(Channel channel) {
        return channel.getProgrammesSnapshot().parallelStream()
                .filter(p -> p.getDurationSeconds() > 0)
                .map(Programme::getTitle)
                .sorted()
                .collect(Collectors.toList());
    }

    // Parallel stream reduction example.
    public int getTotalDurationParallel(Channel channel) {
        return channel.getProgrammesSnapshot().parallelStream()
                .map(Programme::getDurationSeconds)
                .reduce(0, Integer::sum);
    }

    // Parallel processing splits the source, processes parts, then combines results.
    public String getParallelScheduleSummary(Channel channel) {
        List<String> titles = getProgrammeTitlesParallel(channel);
        int totalSeconds = getTotalDurationParallel(channel);
        return String.join(", ", titles) + " | Total: " + totalSeconds + " seconds";
    }
}
