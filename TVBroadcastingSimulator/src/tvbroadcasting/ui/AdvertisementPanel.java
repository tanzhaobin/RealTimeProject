package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;

/** Advertisement queue per channel: add, remove, see what plays in the next break (Person 3). */
public class AdvertisementPanel extends JPanel {
    private final MainFrame owner;
    private final ChannelManager channelManager;
    private final JComboBox<Object> filter = new JComboBox<>();
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Order", "Channel", "Advertisement", "Duration", "Plays left"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final List<Advertisement> rowAds = new ArrayList<>();
    private final List<Channel> rowChannels = new ArrayList<>();
    private String lastSignature = "";

    public AdvertisementPanel(MainFrame owner, ChannelManager channelManager) {
        this.owner = owner;
        this.channelManager = channelManager;
        setLayout(new BorderLayout(0, 12));
        setBorder(new EmptyBorder(16, 20, 8, 20));
        setOpaque(false);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        bar.add(Theme.label("Channel", java.awt.Font.BOLD, 12f, Theme.MUTED));
        bar.add(filter);
        JButton add = Theme.button("Add Advertisement", Theme.GREEN);
        JButton remove = Theme.button("Remove", Theme.RED);
        add.addActionListener(e -> addAd());
        remove.addActionListener(e -> removeAd());
        bar.add(add);
        bar.add(remove);
        add(bar, BorderLayout.NORTH);

        Theme.styleTable(table);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Theme.CARD);
        add(scroll, BorderLayout.CENTER);
        add(Theme.label("Advertisements play in their own thread between programmes. The broadcast thread joins it, "
                + "so the next programme starts only after the advertisement finishes.",
                java.awt.Font.PLAIN, 12f, Theme.MUTED), BorderLayout.SOUTH);

        filter.addActionListener(e -> { lastSignature = ""; refresh(); });
        reloadChannels();
    }

    public void reloadChannels() {
        Object selected = filter.getSelectedItem();
        filter.removeAllItems();
        filter.addItem("All channels");
        for (Channel c : channelManager.getAllChannels()) filter.addItem(c);
        if (selected != null) filter.setSelectedItem(selected);
        lastSignature = "";
    }

    private List<Channel> visible() {
        Object s = filter.getSelectedItem();
        return s instanceof Channel ? List.of((Channel) s) : channelManager.getAllChannels();
    }

    public void refresh() {
        List<Object[]> rows = new ArrayList<>();
        List<Advertisement> ads = new ArrayList<>();
        List<Channel> chans = new ArrayList<>();
        StringBuilder sig = new StringBuilder();
        for (Channel channel : visible()) {
            int order = 1;
            for (Advertisement ad : channel.getAdvertisementSnapshot()) {
                Object[] row = {order++, channel.getName(), ad.getTitle(), ad.getDurationSeconds() + " s", ad.getRemainingPlays()};
                rows.add(row);
                ads.add(ad);
                chans.add(channel);
                for (Object v : row) sig.append(v).append('|');
            }
        }
        if (sig.toString().equals(lastSignature)) return;
        lastSignature = sig.toString();
        model.setRowCount(0);
        rowAds.clear();
        rowChannels.clear();
        for (int i = 0; i < rows.size(); i++) {
            model.addRow(rows.get(i));
            rowAds.add(ads.get(i));
            rowChannels.add(chans.get(i));
        }
    }

    private void addAd() {
        Object s = filter.getSelectedItem();
        JComboBox<Channel> channelBox = new JComboBox<>();
        for (Channel c : channelManager.getAllChannels()) channelBox.addItem(c);
        if (s instanceof Channel) channelBox.setSelectedItem(s);
        JTextField title = new JTextField(18);
        JSpinner duration = new JSpinner(new SpinnerNumberModel(5, 1, 120, 1));
        JSpinner plays = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
        Object[] fields = {"Channel", channelBox, "Advertisement title", title, "Duration (seconds)", duration,
                "Number of breaks to play in", plays};
        if (JOptionPane.showConfirmDialog(owner, fields, "Add Advertisement", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            Channel channel = (Channel) channelBox.getSelectedItem();
            channel.addAdvertisement(new Advertisement(title.getText(), (Integer) duration.getValue(), (Integer) plays.getValue()));
            owner.note("ADS", channel.getName() + ": advertisement \"" + title.getText().trim() + "\" queued");
            lastSignature = "";
            owner.refreshAll();
        } catch (IllegalArgumentException ex) {
            owner.showError(ex.getMessage());
        }
    }

    private void removeAd() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= rowAds.size()) {
            owner.showError("Select an advertisement first.");
            return;
        }
        rowChannels.get(row).removeAdvertisement(rowAds.get(row));
        lastSignature = "";
        owner.refreshAll();
    }
}
