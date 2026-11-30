package tvbroadcasting.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import tvbroadcasting.model.Channel;

public class ChannelManager {
    private final List<Channel> channels = new ArrayList<>();
    private final AtomicInteger channelCount = new AtomicInteger();

    public synchronized Channel createChannel(String id, String name) {
        Channel channel = new Channel(id, name);
        channels.add(channel);
        channelCount.incrementAndGet();
        return channel;
    }

    public synchronized List<Channel> getAllChannels() {
        return new ArrayList<>(channels);
    }

    public synchronized Channel findChannel(String id) {
        return channels.stream().filter(c -> c.getId().equals(id)).findFirst().orElse(null);
    }

    public int getChannelCount() { return channelCount.get(); }
}
