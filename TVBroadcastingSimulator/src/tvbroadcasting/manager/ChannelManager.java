package tvbroadcasting.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import tvbroadcasting.model.Channel;

/**
 * Creates and keeps track of all TV channels (Person 1).
 * An AtomicInteger gives thread-safe channel numbering and counting.
 */
public class ChannelManager {
    private final List<Channel> channels = new ArrayList<>();
    private final AtomicInteger channelCount = new AtomicInteger();
    private final AtomicInteger idSequence = new AtomicInteger();

    public synchronized Channel createChannel(String id, String name) {
        Channel channel = new Channel(id, name);
        channels.add(channel);
        channelCount.incrementAndGet();
        return channel;
    }

    /** Creates a channel with the next free id (CH1, CH2, ...). */
    public synchronized Channel createChannel(String name) {
        String id;
        do {
            id = "CH" + idSequence.incrementAndGet();
        } while (findChannel(id) != null);
        return createChannel(id, name);
    }

    /** A channel can only be removed while it is not broadcasting. */
    public synchronized boolean removeChannel(Channel channel) {
        if (channel.isRunning()) return false;
        boolean removed = channels.remove(channel);
        if (removed) channelCount.decrementAndGet();
        return removed;
    }

    public synchronized List<Channel> getAllChannels() {
        return new ArrayList<>(channels);
    }

    public synchronized Channel findChannel(String id) {
        return channels.stream().filter(c -> c.getId().equals(id)).findFirst().orElse(null);
    }

    public boolean nameExists(String name) {
        return getAllChannels().stream().anyMatch(c -> c.getName().equalsIgnoreCase(name));
    }

    public int getChannelCount() { return channelCount.get(); }
}
