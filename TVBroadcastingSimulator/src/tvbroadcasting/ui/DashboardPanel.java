package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.ChannelStatus;
import tvbroadcasting.service.ThreadController;

/** Broadcast dashboard: summary tiles and one live card per channel (Person 1). */
public class DashboardPanel extends JPanel {
    private final ChannelManager channelManager;
    private final ThreadController threadController;
    private final ChannelCard.Actions actions;
    private final JPanel grid = new JPanel(new GridLayout(0, 3, 16, 16));
    private final Map<String, ChannelCard> cards = new LinkedHashMap<>();
    private final Tile channelsTile = new Tile("CHANNELS", Theme.ACCENT);
    private final Tile onAirTile = new Tile("ON AIR", Theme.GREEN);
    private final Tile adsTile = new Tile("ADS QUEUED", Theme.PURPLE);
    private final Tile alertsTile = new Tile("LIVE EMERGENCIES", Theme.RED);

    public DashboardPanel(ChannelManager channelManager, ThreadController threadController, ChannelCard.Actions actions) {
        this.channelManager = channelManager;
        this.threadController = threadController;
        this.actions = actions;
        setLayout(new BorderLayout(0, 14));
        setBorder(new EmptyBorder(16, 20, 8, 20));
        setOpaque(false);

        JPanel tiles = new JPanel(new GridLayout(1, 4, 14, 0));
        tiles.setOpaque(false);
        tiles.add(channelsTile);
        tiles.add(onAirTile);
        tiles.add(adsTile);
        tiles.add(alertsTile);
        add(tiles, BorderLayout.NORTH);

        grid.setOpaque(false);
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(grid, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(wrapper);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);
        reloadChannels();
    }

    /** Rebuilds the cards (called when a channel is added or removed). */
    public void reloadChannels() {
        grid.removeAll();
        cards.clear();
        for (Channel channel : channelManager.getAllChannels()) {
            ChannelCard card = new ChannelCard(channel, actions);
            cards.put(channel.getId(), card);
            grid.add(card);
        }
        grid.revalidate();
        grid.repaint();
    }

    public void refresh(boolean flash) {
        List<Channel> channels = channelManager.getAllChannels();
        int onAir = 0;
        int ads = 0;
        for (Channel channel : channels) {
            ChannelCard card = cards.get(channel.getId());
            if (card != null) card.update(flash);
            ChannelStatus status = channel.getStatus();
            if (status == ChannelStatus.BROADCASTING || status == ChannelStatus.ADVERTISEMENT) onAir++;
            ads += channel.getAdvertisementSnapshot().size();
        }
        channelsTile.set(String.valueOf(channels.size()));
        onAirTile.set(onAir + " / " + channels.size());
        adsTile.set(String.valueOf(ads));
        alertsTile.set(String.valueOf(threadController.getLiveAlerts().size()));
    }

    private static final class Tile extends Theme.RoundPanel {
        private final JLabel value = Theme.label("0", Font.BOLD, 26f, Theme.TEXT);

        Tile(String caption, Color accent) {
            super(Theme.CARD, Theme.BORDER, 18);
            setLayout(new BorderLayout());
            setBorder(new EmptyBorder(10, 16, 10, 16));
            add(Theme.label(caption, Font.BOLD, 10f, accent), BorderLayout.NORTH);
            add(value, BorderLayout.CENTER);
            setPreferredSize(new Dimension(100, 70));
        }

        void set(String text) { value.setText(text); }
    }
}
