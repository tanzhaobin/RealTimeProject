package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import tvbroadcasting.model.Advertisement;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.ChannelStatus;
import tvbroadcasting.model.EmergencyAlert;
import tvbroadcasting.model.Programme;

/**
 * Live card for one channel: status, current programme, countdown, next programme,
 * advertisement information, emergency strip and quick controls.
 */
public class ChannelCard extends Theme.RoundPanel {

    public interface Actions {
        void toggleRun(Channel channel);
        void togglePause(Channel channel);
        void openEmergency(Channel channel);
        void openDelay(Channel channel);
    }

    private final Channel channel;

    private final Theme.Pill statusPill = new Theme.Pill("STOPPED", Theme.GRAY);
    private final JLabel nowCaption = Theme.label("NOW ON AIR", Font.BOLD, 10f, Theme.MUTED);
    private final JLabel nowTitle = Theme.label("-", Font.BOLD, 18f, Theme.TEXT);
    private final JLabel nowMeta = Theme.label(" ", Font.PLAIN, 12f, Theme.MUTED);
    private final JLabel countdown = Theme.label("--:--", Font.BOLD, 34f, Theme.TEXT);
    private final JLabel countdownCaption = Theme.label("time left", Font.PLAIN, 11f, Theme.MUTED);
    private final Theme.Bar progress = new Theme.Bar();
    private final JLabel nextTitle = Theme.label("-", Font.BOLD, 13f, Theme.TEXT);
    private final JLabel nextTime = Theme.label(" ", Font.PLAIN, 12f, Theme.MUTED);
    private final JLabel infoLine = Theme.label(" ", Font.PLAIN, 12f, Theme.MUTED);

    private final Theme.RoundPanel alertStrip = new Theme.RoundPanel(new Color(0x141E33), Theme.BORDER, 12);
    private final Theme.WarningIcon alertIcon = new Theme.WarningIcon(22);
    private final JLabel alertHeadline = Theme.label("No active emergency", Font.BOLD, 12f, Theme.MUTED);
    private final JLabel alertMessage = Theme.label(" ", Font.PLAIN, 12f, Theme.TEXT);
    private final JLabel alertTime = Theme.label(" ", Font.BOLD, 12f, Theme.TEXT);
    private final Theme.Bar alertBar = new Theme.Bar();

    private final Theme.RoundButton runButton = (Theme.RoundButton) Theme.button("Start", Theme.GREEN);
    private final Theme.RoundButton pauseButton = (Theme.RoundButton) Theme.button("Pause", Theme.AMBER);
    private final JButton alertButton = Theme.button("Alert", Theme.RED);
    private final JButton delayButton = Theme.button("Delay", Theme.BLUE);

    public ChannelCard(Channel channel, Actions actions) {
        super(Theme.CARD, Theme.BORDER, 22);
        this.channel = channel;
        setLayout(new GridBagLayout());
        setBorder(new EmptyBorder(16, 18, 16, 18));
        setPreferredSize(new Dimension(340, 430));

        int row = 0;
        add(buildHeader(), cell(row++, 0));
        add(nowCaption, cell(row++, 12));
        add(nowTitle, cell(row++, 2));
        add(nowMeta, cell(row++, 0));
        add(buildCountdown(), cell(row++, 8));
        add(progress, cell(row++, 4));
        add(buildNext(), cell(row++, 12));
        add(infoLine, cell(row++, 8));
        buildAlertStrip();
        add(alertStrip, cell(row++, 10));
        JPanel buttons = new JPanel(new GridLayout(1, 4, 6, 0));
        buttons.setOpaque(false);
        buttons.add(runButton);
        buttons.add(pauseButton);
        buttons.add(alertButton);
        buttons.add(delayButton);
        for (JButton b : new JButton[]{runButton, pauseButton, alertButton, delayButton}) {
            b.setBorder(new EmptyBorder(8, 4, 8, 4));
        }
        GridBagConstraints last = cell(row, 12);
        last.weighty = 1;
        last.anchor = GridBagConstraints.SOUTH;
        add(buttons, last);

        runButton.addActionListener(e -> actions.toggleRun(channel));
        pauseButton.addActionListener(e -> actions.togglePause(channel));
        alertButton.addActionListener(e -> actions.openEmergency(channel));
        delayButton.addActionListener(e -> actions.openDelay(channel));
        alertButton.setToolTipText("Open the Emergency Centre for this channel");
        delayButton.setToolTipText("Report a programme delay and adjust the timetable");
        update(false);
    }

    private static GridBagConstraints cell(int row, int top) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(top, 0, 0, 0);
        return c;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        JPanel names = new JPanel(new GridLayout(2, 1));
        names.setOpaque(false);
        names.add(Theme.label(channel.getName(), Font.BOLD, 17f, Theme.TEXT));
        names.add(Theme.label("Channel " + channel.getId(), Font.PLAIN, 11f, Theme.MUTED));
        header.add(names, BorderLayout.CENTER);
        JPanel pillWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        pillWrap.setOpaque(false);
        pillWrap.add(statusPill);
        header.add(pillWrap, BorderLayout.EAST);
        return header;
    }

    private JPanel buildCountdown() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        countdown.setFont(Theme.mono(Font.BOLD, 34f));
        panel.add(countdown, BorderLayout.WEST);
        JPanel cap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 16));
        cap.setOpaque(false);
        cap.add(countdownCaption);
        panel.add(cap, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildNext() {
        JPanel panel = new JPanel(new GridLayout(3, 1));
        panel.setOpaque(false);
        panel.add(Theme.label("UP NEXT", Font.BOLD, 10f, Theme.MUTED));
        panel.add(nextTitle);
        panel.add(nextTime);
        return panel;
    }

    private void buildAlertStrip() {
        alertStrip.setLayout(new GridBagLayout());
        alertStrip.setBorder(new EmptyBorder(8, 10, 8, 10));
        alertStrip.setPreferredSize(new Dimension(100, 86));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridheight = 2;
        c.insets = new Insets(0, 0, 0, 8);
        alertStrip.add(alertIcon, c);
        c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        alertStrip.add(alertHeadline, c);
        c = new GridBagConstraints();
        c.gridx = 2;
        c.gridy = 0;
        alertStrip.add(alertTime, c);
        c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        alertStrip.add(alertMessage, c);
        c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 3;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(6, 0, 0, 0);
        alertStrip.add(alertBar, c);
        alertIcon.setColour(Theme.GRAY);
    }

    private static String clock(int seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "...";
    }

    /** Reads the channel's state and refreshes every label. Called on the Swing thread. */
    public void update(boolean flash) {
        ChannelStatus status = channel.getStatus();
        Color statusColour = Theme.statusColor(status);
        statusPill.setText(status.getLabel().toUpperCase());
        statusPill.setColour(statusColour);

        Programme current = channel.getCurrentProgramme();
        int remaining = channel.getRemainingSeconds();
        if (current != null) {
            nowTitle.setText(shorten(current.getTitle(), 26));
            nowMeta.setText(current.getCategory() + "   \u2022   " + current.getTimeRange());
            countdown.setText(clock(remaining));
            double done = 1.0 - remaining / (double) Math.max(1, current.getDurationSeconds());
            progress.set(done, statusColour);
            countdownCaption.setText(status == ChannelStatus.EMERGENCY ? "paused" : "time left");
        } else {
            nowTitle.setText(status == ChannelStatus.COMPLETED ? "Schedule finished"
                    : status == ChannelStatus.STANDBY ? "Waiting for next programme"
                    : status == ChannelStatus.ADVERTISEMENT ? "Advertisement break" : "Off air");
            nowMeta.setText(" ");
            countdown.setText(status == ChannelStatus.STANDBY ? "T-" + clock(channel.getStandbySeconds()) : "--:--");
            countdownCaption.setText(status == ChannelStatus.STANDBY ? "until start" : " ");
            progress.set(0, statusColour);
        }
        countdown.setForeground(status == ChannelStatus.EMERGENCY ? Theme.RED
                : status == ChannelStatus.PAUSED ? Theme.AMBER : Theme.TEXT);

        Programme next = channel.getNextProgramme();
        nextTitle.setText(next == null ? "No more programmes" : shorten(next.getTitle(), 30));
        nextTime.setText(next == null ? " " : next.getCategory() + "   \u2022   starts " + Programme.format(next.getStartTime()));

        Advertisement ad = channel.getCurrentAd();
        int queued = channel.getAdvertisementSnapshot().size();
        if (ad != null) {
            infoLine.setForeground(Theme.PURPLE);
            infoLine.setText("Advertisement: " + shorten(ad.getTitle(), 22) + "  (" + channel.getAdRemainingSeconds() + "s left)");
        } else {
            infoLine.setForeground(Theme.MUTED);
            infoLine.setText(queued == 0 ? "No advertisements queued" : queued + " advertisement(s) queued for the next break");
        }

        updateAlertStrip(flash);

        runButton.setText(channel.isRunning() ? "Stop" : "Start");
        runButton.setBase(channel.isRunning() ? Theme.GRAY : Theme.GREEN);
        pauseButton.setText(channel.isPaused() ? "Resume" : "Pause");
        pauseButton.setEnabled(channel.isRunning());
        alertButton.setEnabled(channel.isRunning() && channel.getActiveAlert() == null);
        delayButton.setEnabled(true);
    }

    private void updateAlertStrip(boolean flash) {
        EmergencyAlert alert = channel.getActiveAlert();
        if (alert == null) {
            alertStrip.setColors(new Color(0x141E33), Theme.BORDER);
            alertIcon.setColour(Theme.GRAY);
            alertHeadline.setText("No active emergency");
            alertHeadline.setForeground(Theme.MUTED);
            alertMessage.setText(" ");
            alertTime.setText(" ");
            alertBar.set(0, Theme.RED);
            return;
        }
        Color severity = Theme.severityColor(alert.getSeverity());
        alertStrip.setColors(Theme.withAlpha(severity, flash ? 90 : 55), severity);
        alertIcon.setColour(Color.WHITE);
        alertHeadline.setText(alert.getHeadline());
        alertHeadline.setForeground(Color.WHITE);
        alertMessage.setText(shorten(alert.getMessage(), 46));
        alertMessage.setToolTipText(alert.getMessage());
        int remaining = alert.getRemainingSeconds();
        alertTime.setText(alert.getState() == EmergencyAlert.State.AWAITING_DECISION
                ? "decision" : remaining + "s / " + alert.getDurationSeconds() + "s");
        alertBar.set(1.0 - remaining / (double) alert.getDurationSeconds(), severity);
    }

    public Channel getChannel() { return channel; }
}
