package tvbroadcasting.manager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.Programme;

/**
 * Programme management and timetable validation (Person 2).
 * Add / edit / delete are validated while holding the channel's schedule lock, so two
 * threads can never insert overlapping programmes at the same time.
 * Parallel streams are used for validation, reduction and merging.
 */
public class ScheduleManager {
    public static final int MAX_DURATION_SECONDS = 6 * 3600;

    // ------------------------------------------------------------------ create / edit / delete

    /** Parses "HH:mm:ss" (or "HH:mm") into today's date. Blank text means "after the last programme". */
    public LocalDateTime parseStart(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            LocalTime time = LocalTime.parse(text.trim());
            return LocalDateTime.of(LocalDate.now(), time).withNano(0);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Start time must look like 14:30:00 (HH:mm:ss).");
        }
    }

    /** @return null when added, otherwise an error message. */
    public String addProgramme(Channel channel, String title, String category, int duration,
                               LocalDateTime start) {
        channel.lockSchedule();
        try {
            String error = validateFields(channel, null, title, duration);
            if (error != null) return error;
            LocalDateTime startTime = start != null ? start : channel.getNextFreeStartTime();
            Programme candidate;
            try {
                candidate = new Programme(title, category, duration, startTime);
            } catch (IllegalArgumentException e) {
                return e.getMessage();
            }
            error = validatePlacement(channel, candidate, null);
            if (error != null) return error;
            channel.addProgramme(candidate);
            return null;
        } finally {
            channel.unlockSchedule();
        }
    }

    public String addProgramme(Channel channel, String title, String category, int duration) {
        return addProgramme(channel, title, category, duration, null);
    }

    /** @return null when updated, otherwise an error message. */
    public String updateProgramme(Channel channel, Programme target, String title, String category,
                                  int duration, LocalDateTime start) {
        channel.lockSchedule();
        try {
            if (channel.isProgrammeLocked(target)) return "This programme is on air and cannot be edited.";
            String error = validateFields(channel, target, title, duration);
            if (error != null) return error;
            LocalDateTime startTime = start != null ? start : target.getStartTime();
            Programme candidate;
            try {
                candidate = new Programme(title, category, duration, startTime);
            } catch (IllegalArgumentException e) {
                return e.getMessage();
            }
            error = validatePlacement(channel, candidate, target);
            if (error != null) return error;
            return channel.updateProgramme(target, title, category, duration, startTime)
                    ? null : "Programme could not be updated.";
        } finally {
            channel.unlockSchedule();
        }
    }

    public boolean updateProgramme(Channel channel, String oldTitle, String newTitle, String category, int duration) {
        Programme target = channel.findProgrammeByTitle(oldTitle);
        return target != null
                && updateProgramme(channel, target, newTitle, category, duration, null) == null;
    }

    /** @return null when deleted, otherwise an error message. */
    public String deleteProgramme(Channel channel, Programme programme) {
        channel.lockSchedule();
        try {
            if (channel.isProgrammeLocked(programme)) return "This programme is on air and cannot be deleted.";
            return channel.removeProgramme(programme) ? null : "Programme not found.";
        } finally {
            channel.unlockSchedule();
        }
    }

    public boolean deleteProgramme(Channel channel, String title) {
        Programme target = channel.findProgrammeByTitle(title);
        return target != null && deleteProgramme(channel, target) == null;
    }

    private String validateFields(Channel channel, Programme ignore, String title, int duration) {
        if (title == null || title.isBlank()) return "Title is required.";
        if (duration <= 0) return "Duration must be a positive number of seconds.";
        if (duration > MAX_DURATION_SECONDS) return "Duration cannot be longer than " + MAX_DURATION_SECONDS + " seconds.";
        boolean duplicate = channel.getProgrammesSnapshot().stream()
                .filter(p -> p != ignore)
                .anyMatch(p -> p.getTitle().equalsIgnoreCase(title.trim()));
        return duplicate ? "A programme with this title already exists on this channel." : null;
    }

    private String validatePlacement(Channel channel, Programme candidate, Programme ignore) {
        LocalDateTime earliest = channel.getEarliestAllowedStart();
        if (earliest != null && candidate.getStartTime().isBefore(earliest)) {
            return "The start time is in the part of the timetable that has already been broadcast (after "
                    + Programme.format(earliest) + " is allowed).";
        }
        Optional<Programme> clash = findClash(channel.getProgrammesSnapshot(), candidate, ignore);
        return clash.map(p -> "Overlaps with \"" + p.getTitle() + "\" (" + p.getTimeRange() + ").").orElse(null);
    }

    /** Parallel stream: is any other programme in the same time window? */
    public Optional<Programme> findClash(List<Programme> existing, Programme candidate, Programme ignore) {
        return existing.parallelStream()
                .filter(p -> p != ignore)
                .filter(p -> p.overlaps(candidate))
                .findAny();
    }

    // ------------------------------------------------------------------ timetable queries

    /** Timetable sorted by start time. */
    public List<Programme> getTimetable(Channel channel) {
        return channel.getProgrammesSnapshot().stream()
                .sorted(Comparator.comparing(Programme::getStartTime))
                .collect(Collectors.toList());
    }

    public Programme getCurrentProgramme(Channel channel) { return channel.getCurrentProgramme(); }

    public Programme getNextProgramme(Channel channel) { return channel.getNextProgramme(); }

    public List<Programme> getUpcomingProgrammes(Channel channel, int limit) {
        return channel.getUpcomingProgrammes().stream().limit(limit).collect(Collectors.toList());
    }

    // ------------------------------------------------------------------ parallel stream processing

    /** Finds overlapping neighbours in a sorted timetable using a parallel stream over index pairs. */
    public List<String> findOverlaps(List<Programme> sortedProgrammes) {
        return IntStream.range(0, Math.max(0, sortedProgrammes.size() - 1))
                .parallel()
                .filter(i -> sortedProgrammes.get(i).overlaps(sortedProgrammes.get(i + 1)))
                .mapToObj(i -> sortedProgrammes.get(i).getTitle() + " overlaps " + sortedProgrammes.get(i + 1).getTitle())
                .collect(Collectors.toList());
    }

    public List<String> findOverlaps(Channel channel) {
        return findOverlaps(getTimetable(channel));
    }

    /** Validates every channel in parallel and merges the results into one list. */
    public List<String> validateAllChannels(List<Channel> channels) {
        return channels.parallelStream()
                .flatMap(c -> findOverlaps(c).stream().map(msg -> c.getName() + ": " + msg))
                .collect(Collectors.toList());
    }

    // Pipeline: source -> filter -> map -> sorted -> collect.
    public List<String> getProgrammeTitlesParallel(Channel channel) {
        return channel.getProgrammesSnapshot().parallelStream()
                .filter(p -> p.getDurationSeconds() > 0)
                .map(Programme::getTitle)
                .sorted()
                .collect(Collectors.toList());
    }

    // Reduction: the list is split, each part is summed, then the partial sums are merged.
    public int getTotalDurationParallel(Channel channel) {
        return totalDuration(channel.getProgrammesSnapshot(), true);
    }

    public int totalDuration(List<Programme> programmes, boolean parallel) {
        return (parallel ? programmes.parallelStream() : programmes.stream())
                .map(Programme::getDurationSeconds)
                .reduce(0, Integer::sum);
    }

    /** Decomposition + merging: seconds per category using a concurrent grouping collector. */
    public Map<String, Integer> getCategoryDurations(List<Programme> programmes, boolean parallel) {
        ConcurrentMap<String, Integer> result = (parallel ? programmes.parallelStream() : programmes.stream())
                .collect(Collectors.groupingByConcurrent(Programme::getCategory,
                        Collectors.summingInt(Programme::getDurationSeconds)));
        return result;
    }

    public String getParallelScheduleSummary(Channel channel) {
        List<String> titles = getProgrammeTitlesParallel(channel);
        int totalSeconds = getTotalDurationParallel(channel);
        return channel.getName() + ": " + String.join(", ", titles) + " | Total: " + totalSeconds + " seconds";
    }

    /** Text summary used by the timetable screen. */
    public String getTimetableSummary(List<Channel> channels) {
        List<Programme> all = channels.parallelStream()
                .flatMap(c -> c.getProgrammesSnapshot().stream())
                .collect(Collectors.toList());
        int total = totalDuration(all, true);
        Map<String, Integer> byCategory = getCategoryDurations(all, true);
        String categories = byCategory.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> e.getKey() + " " + e.getValue() + "s")
                .collect(Collectors.joining(", "));
        List<String> problems = validateAllChannels(channels);
        return all.size() + " programmes  |  total " + total + "s  |  " + categories + "  |  "
                + (problems.isEmpty() ? "no scheduling conflicts" : problems.size() + " conflict(s): " + problems.get(0));
    }
}
