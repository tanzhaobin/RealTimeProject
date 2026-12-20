package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.EmergencyAlert;
import tvbroadcasting.service.ThreadController;

/**
 * Emergency Centre (Person 4): choose the kind of emergency, its severity, the message and how
 * long it stays on air. A preview shows exactly what viewers will see, and the alert log shows
 * every announcement with its duration and outcome.
 */
public class EmergencyPanel extends JPanel {
    private static final String ALL_CHANNELS = "ALL CHANNELS";

    private final MainFrame owner;
    private final ChannelManager channelManager;
    private final ThreadController threadController;

    private final JComboBox<Object> targetBox = new JComboBox<>();
    private final JComboBox<EmergencyAlert.Type> typeBox = new JComboBox<>(EmergencyAlert.Type.values());
    private final JComboBox<EmergencyAlert.Severity> severityBox = new JComboBox<>(EmergencyAlert.Severity.values());
    private final JTextArea messageArea = new JTextArea(3, 24);
    private final JSpinner durationSpinner = new JSpinner(new SpinnerNumberModel(20, 3, 600, 1));
    private final Preview preview = new Preview();

    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"#", "Time", "Type", "Severity", "Channel", "Message", "Duration", "Time left", "State"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final List<EmergencyAlert> rowAlerts = new ArrayList<>();
    private String lastSignature = "";
    private boolean loadingChannels;

    public EmergencyPanel(MainFrame owner, ChannelManager channelManager, ThreadController threadController) {
        this.owner = owner;
        this.channelManager = channelManager;
        this.threadController = threadController;
        setLayout(new BorderLayout(0, 14));
        setBorder(new EmptyBorder(16, 20, 8, 20));
        setOpaque(false);

        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false);
        top.add(buildForm(), BorderLayout.WEST);
        top.add(preview, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        Theme.styleTable(table);
        int[] widths = {40, 80, 130, 80, 130, 330, 80, 80, 190};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        Map<String, Color> severity = new LinkedHashMap<>();
        severity.put("CRITICAL", Theme.RED);
        severity.put("WARNING", Theme.AMBER);
        severity.put("ADVISORY", Theme.BLUE);
        Theme.colourColumn(table, 3, severity);
        Map<String, Color> state = new LinkedHashMap<>();
        state.put("ON AIR", Theme.RED);
        state.put("AWAITING", Theme.AMBER);
        state.put("FINISHED", Theme.GREEN);
        state.put("NOT BROADCAST", Theme.MUTED);
        Theme.colourColumn(table, 8, state);

        JPanel logPanel = new JPanel(new BorderLayout(0, 8));
        logPanel.setOpaque(false);
        JPanel logHeader = new JPanel(new BorderLayout());
        logHeader.setOpaque(false);
        logHeader.add(Theme.label("Emergency announcements", java.awt.Font.BOLD, 14f, Theme.TEXT), BorderLayout.WEST);
        JButton endEarly = Theme.button("End Selected Early", Theme.AMBER);
        endEarly.addActionListener(e -> endSelectedEarly());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(endEarly);
        logHeader.add(right, BorderLayout.EAST);
        logPanel.add(logHeader, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Theme.CARD);
        logPanel.add(scroll, BorderLayout.CENTER);
        add(logPanel, BorderLayout.CENTER);

        typeBox.addActionListener(e -> {
            messageArea.setText(((EmergencyAlert.Type) typeBox.getSelectedItem()).getSampleMessage());
            updatePreview();
        });
        severityBox.setSelectedItem(EmergencyAlert.Severity.CRITICAL);
        messageArea.setText(EmergencyAlert.Type.SEVERE_WEATHER.getSampleMessage());
        severityBox.addActionListener(e -> updatePreview());
        durationSpinner.addChangeListener(e -> updatePreview());
        messageArea.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { updatePreview(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { updatePreview(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { updatePreview(); }
        });
        reloadChannels();
        updatePreview();
    }

    private JPanel buildForm() {
        Theme.RoundPanel form = new Theme.RoundPanel(Theme.CARD, Theme.BORDER, 20);
        form.setLayout(new GridBagLayout());
        form.setBorder(new EmptyBorder(16, 18, 16, 18));
        form.setPreferredSize(new Dimension(520, 360));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 10, 0);
        form.add(Theme.label("Broadcast an emergency announcement", java.awt.Font.BOLD, 15f, Theme.TEXT), c);

        addRow(form, 1, "Channel", targetBox);
        addRow(form, 2, "Emergency type", typeBox);
        addRow(form, 3, "Severity", severityBox);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setBackground(Theme.SURFACE);
        messageArea.setForeground(Theme.TEXT);
        messageArea.setCaretColor(Theme.TEXT);
        messageArea.setBorder(new EmptyBorder(6, 8, 6, 8));
        JScrollPane messageScroll = new JScrollPane(messageArea);
        messageScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        messageScroll.setPreferredSize(new Dimension(300, 80));
        addRow(form, 4, "Message on air", messageScroll);

        JPanel durationRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        durationRow.setOpaque(false);
        durationSpinner.setPreferredSize(new Dimension(80, 30));
        durationRow.add(durationSpinner);
        durationRow.add(Theme.label("seconds", java.awt.Font.PLAIN, 12f, Theme.MUTED));
        for (int seconds : new int[]{10, 20, 30, 60}) {
            JButton quick = Theme.button(seconds + "s", Theme.CARD_LIGHT);
            quick.addActionListener(e -> durationSpinner.setValue(seconds));
            durationRow.add(quick);
        }
        addRow(form, 5, "Duration", durationRow);

        JButton broadcast = Theme.button("BROADCAST EMERGENCY NOW", Theme.RED);
        broadcast.addActionListener(e -> broadcast());
        c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 6;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(12, 0, 0, 0);
        form.add(broadcast, c);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(form, BorderLayout.CENTER);
        return wrap;
    }

    private void addRow(JPanel panel, int row, String label, java.awt.Component field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(5, 0, 5, 12);
        panel.add(Theme.label(label, java.awt.Font.PLAIN, 12f, Theme.MUTED), c);
        c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = row;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(5, 0, 5, 0);
        panel.add(field, c);
    }

    // ------------------------------------------------------------------ actions

    public void reloadChannels() {
        loadingChannels = true;
        Object selected = targetBox.getSelectedItem();
        targetBox.removeAllItems();
        targetBox.addItem(ALL_CHANNELS);
        for (Channel channel : channelManager.getAllChannels()) targetBox.addItem(channel);
        if (selected != null) targetBox.setSelectedItem(selected);
        if (targetBox.getSelectedItem() == null) targetBox.setSelectedIndex(0);
        loadingChannels = false;
    }

    public void selectChannel(Channel channel) {
        if (!loadingChannels) targetBox.setSelectedItem(channel);
    }

    private void broadcast() {
        String message = messageArea.getText().trim();
        if (message.isEmpty()) {
            owner.showError("Type the emergency message first.");
            return;
        }
        List<Channel> targets = new ArrayList<>();
        Object selected = targetBox.getSelectedItem();
        if (selected instanceof Channel) targets.add((Channel) selected);
        else targets.addAll(channelManager.getAllChannels());
        targets.removeIf(c -> c.getActiveAlert() != null);
        if (targets.isEmpty()) {
            owner.showError("The selected channel already has an emergency on air.");
            return;
        }
        List<String> names = new ArrayList<>();
        for (Channel channel : targets) names.add(channel.getName());
        EmergencyAlert alert = new EmergencyAlert((EmergencyAlert.Type) typeBox.getSelectedItem(),
                (EmergencyAlert.Severity) severityBox.getSelectedItem(), message,
                (Integer) durationSpinner.getValue(), String.join(", ", names));
        threadController.startEmergency(targets, alert, owner.createDecisionHandler());
        owner.setMessage("Emergency #" + alert.getId() + " broadcast on " + alert.getTargetNames());
        lastSignature = "";
        refresh();
    }

    private void endSelectedEarly() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= rowAlerts.size()) {
            owner.showError("Select a live announcement in the table first.");
            return;
        }
        EmergencyAlert alert = rowAlerts.get(row);
        if (alert.getState() != EmergencyAlert.State.ACTIVE) {
            owner.showError("Only an announcement that is on air can be ended early.");
            return;
        }
        threadController.endEmergencyEarly(alert);
    }

    // ------------------------------------------------------------------ refresh

    private void updatePreview() {
        EmergencyAlert.Type type = (EmergencyAlert.Type) typeBox.getSelectedItem();
        EmergencyAlert.Severity severity = (EmergencyAlert.Severity) severityBox.getSelectedItem();
        if (type == null || severity == null) return;
        preview.show(type.getLabel(), severity, messageArea.getText(), (Integer) durationSpinner.getValue(),
                (Integer) durationSpinner.getValue(), "PREVIEW  -  what viewers will see");
    }

    public void refresh() {
        List<EmergencyAlert> history = new ArrayList<>(threadController.getAlertHistory());
        EmergencyAlert live = null;
        for (EmergencyAlert alert : history) if (alert.isLive()) live = alert;
        if (live != null) {
            preview.show(live.getType().getLabel(), live.getSeverity(), live.getMessage(), live.getRemainingSeconds(),
                    live.getDurationSeconds(), "ON AIR NOW  -  " + live.getTargetNames());
        } else if (preview.isLiveShown()) {
            updatePreview();
        }

        StringBuilder signature = new StringBuilder();
        List<Object[]> rows = new ArrayList<>();
        List<EmergencyAlert> alerts = new ArrayList<>();
        for (int i = history.size() - 1; i >= 0; i--) {
            EmergencyAlert a = history.get(i);
            Object[] row = {a.getId(), a.getIssuedAt().toLocalTime(), a.getType().getLabel(), a.getSeverity().getLabel(),
                    a.getTargetNames(), a.getMessage(), a.getDurationSeconds() + " s",
                    a.isLive() ? a.getRemainingSeconds() + " s" : "-", a.getState().getLabel()};
            rows.add(row);
            alerts.add(a);
            for (Object value : row) signature.append(value).append('|');
        }
        if (signature.toString().equals(lastSignature)) return;
        lastSignature = signature.toString();
        EmergencyAlert selected = table.getSelectedRow() >= 0 && table.getSelectedRow() < rowAlerts.size()
                ? rowAlerts.get(table.getSelectedRow()) : null;
        model.setRowCount(0);
        rowAlerts.clear();
        for (int i = 0; i < rows.size(); i++) {
            model.addRow(rows.get(i));
            rowAlerts.add(alerts.get(i));
        }
        if (selected != null && rowAlerts.indexOf(selected) >= 0) {
            int index = rowAlerts.indexOf(selected);
            table.setRowSelectionInterval(index, index);
        }
    }

    /** TV-style preview of the announcement: type, severity, message and time on air. */
    private static final class Preview extends JComponent {
        private String type = "";
        private EmergencyAlert.Severity severity = EmergencyAlert.Severity.CRITICAL;
        private String message = "";
        private int secondsShown;
        private int totalSeconds = 1;
        private String caption = "";

        Preview() { setPreferredSize(new Dimension(300, 360)); }

        boolean isLiveShown() { return caption.startsWith("ON AIR"); }

        void show(String type, EmergencyAlert.Severity severity, String message, int shown, int total, String caption) {
            this.type = type;
            this.severity = severity;
            this.message = message == null ? "" : message;
            this.secondsShown = shown;
            this.totalSeconds = Math.max(1, total);
            this.caption = caption;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Color accent = Theme.severityColor(severity);
            g2.setColor(new Color(0x05080F));
            g2.fillRoundRect(0, 0, w - 1, h - 1, 22, 22);
            g2.setColor(accent);
            g2.setStroke(new java.awt.BasicStroke(2f));
            g2.drawRoundRect(1, 1, w - 3, h - 3, 22, 22);

            g2.setFont(Theme.font(java.awt.Font.BOLD, 11f));
            g2.setColor(Theme.MUTED);
            g2.drawString(caption, 18, 26);

            g2.setColor(Theme.withAlpha(accent, 230));
            g2.fillRoundRect(18, 40, w - 36, 54, 14, 14);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.font(java.awt.Font.BOLD, 20f));
            g2.drawString("EMERGENCY ALERT", 62, 64);
            g2.setFont(Theme.font(java.awt.Font.BOLD, 12f));
            g2.drawString(type.toUpperCase() + "  |  " + severity.getLabel().toUpperCase(), 62, 83);
            Theme.WarningIcon icon = new Theme.WarningIcon(30);
            icon.setSize(30, 30);
            g2.translate(24, 52);
            icon.paint(g2);
            g2.translate(-24, -52);

            g2.setColor(Color.WHITE);
            g2.setFont(Theme.font(java.awt.Font.PLAIN, 15f));
            drawWrapped(g2, message, 22, 124, w - 44, 22, 5);

            int barY = h - 52;
            g2.setColor(new Color(0x1B2538));
            g2.fillRoundRect(22, barY, w - 44, 10, 10, 10);
            g2.setColor(accent);
            double done = 1.0 - secondsShown / (double) totalSeconds;
            if (caption.startsWith("PREVIEW")) done = 0;
            g2.fillRoundRect(22, barY, (int) ((w - 44) * Math.max(0.02, done)), 10, 10, 10);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.font(java.awt.Font.BOLD, 13f));
            String time = caption.startsWith("PREVIEW")
                    ? "Duration on air: " + totalSeconds + " seconds"
                    : secondsShown + " seconds remaining of " + totalSeconds + " seconds";
            g2.drawString(time, 22, barY + 30);
            g2.dispose();
        }

        private void drawWrapped(Graphics2D g2, String text, int x, int y, int width, int lineHeight, int maxLines) {
            java.awt.FontMetrics fm = g2.getFontMetrics();
            StringBuilder line = new StringBuilder();
            int lines = 0;
            for (String word : text.replace('\n', ' ').split("\\s+")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (fm.stringWidth(candidate) > width && line.length() > 0) {
                    g2.drawString(line.toString(), x, y + lines * lineHeight);
                    lines++;
                    if (lines >= maxLines) return;
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            if (line.length() > 0 && lines < maxLines) g2.drawString(line.toString(), x, y + lines * lineHeight);
        }
    }
}
