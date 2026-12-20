package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.AdjustmentReport;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.EmergencyAlert;
import tvbroadcasting.service.ActivityLog;
import tvbroadcasting.service.EmergencyDecisionHandler;
import tvbroadcasting.service.ThreadController;

/** Main window (Person 1): header, tabs, activity log and shared dialogs. */
public class MainFrame extends JFrame implements ChannelCard.Actions {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ChannelManager channelManager;
    private final ScheduleManager scheduleManager;
    private final ThreadController threadController;
    private final ActivityLog log;

    private final DashboardPanel dashboard;
    private final TimetablePanel timetable;
    private final EmergencyPanel emergency;
    private final AdvertisementPanel advertisements;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JTextArea logArea = new JTextArea();
    private final JLabel message = Theme.label("Ready.", java.awt.Font.PLAIN, 12f, Theme.MUTED);
    private final JLabel clock = Theme.label("", java.awt.Font.BOLD, 20f, Theme.TEXT);
    private final DashboardRefreshTask refreshTask;
    private boolean flash;

    public MainFrame(ChannelManager channelManager, ScheduleManager scheduleManager, ThreadController threadController) {
        super("TV Programme Scheduling and Broadcasting Simulator");
        this.channelManager = channelManager;
        this.scheduleManager = scheduleManager;
        this.threadController = threadController;
        this.log = threadController.getLog();

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1280, 820);
        setMinimumSize(new Dimension(1100, 700));
        setLocationRelativeTo(null);
        getContentPane().setBackground(Theme.BG);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);

        dashboard = new DashboardPanel(channelManager, threadController, this);
        timetable = new TimetablePanel(this, channelManager, scheduleManager);
        emergency = new EmergencyPanel(this, channelManager, threadController);
        advertisements = new AdvertisementPanel(this, channelManager);
        ConcurrencyLabPanel lab = new ConcurrencyLabPanel(this, channelManager, scheduleManager, threadController);
        tabs.setFont(Theme.font(java.awt.Font.BOLD, 13f));
        tabs.addTab("Broadcast Dashboard", dashboard);
        tabs.addTab("Programme Timetable", timetable);
        tabs.addTab("Emergency Centre", emergency);
        tabs.addTab("Advertisements", advertisements);
        tabs.addTab("Concurrency Lab", lab);

        logArea.setEditable(false);
        logArea.setFont(Theme.mono(java.awt.Font.PLAIN, 11.5f));
        logArea.setBackground(new Color(0x070C17));
        logArea.setForeground(new Color(0x9FB3D9));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER));
        logScroll.setPreferredSize(new Dimension(100, 130));
        for (String line : log.getEntries()) logArea.append(line + "\n");
        log.addListener(line -> SwingUtilities.invokeLater(() -> {
            logArea.append(line + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        }));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, logScroll);
        split.setResizeWeight(1.0);
        split.setBorder(null);
        split.setDividerSize(5);
        SwingUtilities.invokeLater(() -> split.setDividerLocation(getHeight() - 250));
        add(split, BorderLayout.CENTER);

        message.setBorder(new EmptyBorder(6, 20, 8, 20));
        add(message, BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { shutdown(); }
        });

        refreshTask = new DashboardRefreshTask(this::refreshAll, 500);
        refreshTask.start();
        refreshAll();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.BG);
        header.setBorder(new EmptyBorder(14, 20, 10, 20));
        JPanel titles = new JPanel(new java.awt.GridLayout(2, 1));
        titles.setOpaque(false);
        titles.add(Theme.label("TV Broadcast Control Room", java.awt.Font.BOLD, 22f, Theme.TEXT));
        titles.add(Theme.label("Programme scheduling and multi-channel broadcasting simulator",
                java.awt.Font.PLAIN, 12f, Theme.MUTED));
        header.add(titles, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        right.setOpaque(false);
        JButton startAll = Theme.button("Start All", Theme.GREEN);
        JButton stopAll = Theme.button("Stop All", Theme.GRAY);
        JButton addChannel = Theme.button("+ Channel", Theme.BLUE);
        startAll.addActionListener(e -> {
            threadController.startAllChannels();
            setMessage("Broadcasting started on all channels.");
        });
        stopAll.addActionListener(e -> {
            threadController.stopAllChannels();
            setMessage("Stop requested for all channels.");
        });
        addChannel.addActionListener(e -> addChannelDialog());
        right.add(startAll);
        right.add(stopAll);
        right.add(addChannel);
        right.add(clock);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    // ------------------------------------------------------------------ refresh

    public void refreshAll() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::refreshAll);
            return;
        }
        flash = !flash;
        clock.setText(LocalTime.now().format(CLOCK));
        dashboard.refresh(flash);
        timetable.refresh();
        emergency.refresh();
        advertisements.refresh();
    }

    // ------------------------------------------------------------------ helpers used by the panels

    public void setMessage(String text) { message.setText(text); }

    public void note(String tag, String text) {
        log.log(tag, text);
        setMessage(text);
    }

    public void showError(String text) {
        JOptionPane.showMessageDialog(this, text, "Input Error", JOptionPane.ERROR_MESSAGE);
    }

    private void reloadAllChannels() {
        dashboard.reloadChannels();
        timetable.reloadChannels();
        emergency.reloadChannels();
        advertisements.reloadChannels();
        refreshAll();
    }

    private void addChannelDialog() {
        String name = JOptionPane.showInputDialog(this, "Channel name:", "New Channel", JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.isBlank()) return;
        if (channelManager.nameExists(name.trim())) {
            showError("A channel with this name already exists.");
            return;
        }
        Channel channel = channelManager.createChannel(name.trim());
        note("CHANNEL", "Channel \"" + channel.getName() + "\" created (" + channel.getId() + ")");
        reloadAllChannels();
    }

    /** Dialog shown by the emergency thread when the announcement ends. Runs on the Swing thread. */
    public EmergencyDecisionHandler createDecisionHandler() {
        return (alert, affected) -> {
            AtomicReference<EmergencyDecisionHandler.Decision> result = new AtomicReference<>(EmergencyDecisionHandler.Decision.RESUME);
            Runnable ask = () -> {
                StringBuilder names = new StringBuilder();
                for (Channel c : affected) {
                    if (names.length() > 0) names.append(", ");
                    names.append(c.getName());
                    if (c.getCurrentProgramme() != null) names.append(" (").append(c.getCurrentProgramme().getTitle()).append(")");
                }
                int choice = JOptionPane.showOptionDialog(this,
                        "Emergency \"" + alert.getType().getLabel() + "\" has finished (" + alert.getDurationSeconds() + "s on air).\n"
                                + "Interrupted: " + names + "\nWhat should happen to the interrupted programme?",
                        "Emergency Completed", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null,
                        new Object[]{"Resume programme", "Skip programme"}, "Resume programme");
                result.set(choice == 1 ? EmergencyDecisionHandler.Decision.SKIP : EmergencyDecisionHandler.Decision.RESUME);
            };
            try {
                SwingUtilities.invokeAndWait(ask);
            } catch (Exception e) {
                return EmergencyDecisionHandler.Decision.RESUME;
            }
            return result.get();
        };
    }

    public void openDelayDialog(Channel channel) {
        JTextField reason = new JTextField("Live event overran");
        JSpinner seconds = new JSpinner(new SpinnerNumberModel(10, 1, 3600, 1));
        Object[] fields = {"Delay (seconds)", seconds, "Reason", reason};
        if (JOptionPane.showConfirmDialog(this, fields, "Report Delay - " + channel.getName(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        threadController.adjustTimetable(channel, (Integer) seconds.getValue(), reason.getText().trim(), report ->
                SwingUtilities.invokeLater(() -> {
                    setMessage(report.getSummary());
                    JTextArea area = new JTextArea(report.toDetailText(), 12, 52);
                    area.setEditable(false);
                    area.setFont(Theme.mono(java.awt.Font.PLAIN, 12f));
                    JOptionPane.showMessageDialog(this, new JScrollPane(area), "Updated Timetable",
                            report.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                }));
    }

    // ------------------------------------------------------------------ ChannelCard.Actions

    @Override public void toggleRun(Channel channel) {
        if (channel.isRunning()) {
            threadController.stopChannel(channel);
            setMessage(channel.getName() + ": stop requested.");
        } else {
            threadController.startChannel(channel);
            setMessage(channel.getName() + ": broadcasting started.");
        }
    }

    @Override public void togglePause(Channel channel) { threadController.togglePause(channel); }

    @Override public void openEmergency(Channel channel) {
        emergency.selectChannel(channel);
        tabs.setSelectedComponent(emergency);
    }

    @Override public void openDelay(Channel channel) { openDelayDialog(channel); }

    private void shutdown() {
        refreshTask.stop();
        threadController.stopAllChannels();
        threadController.joinAllThreadsAsync();
        dispose();
    }
}
