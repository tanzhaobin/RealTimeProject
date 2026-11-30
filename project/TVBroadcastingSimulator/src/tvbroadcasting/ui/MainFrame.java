package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.Programme;
import tvbroadcasting.service.ThreadController;

public class MainFrame extends JFrame {
    private final ChannelManager channelManager;
    private final ScheduleManager scheduleManager;
    private final ThreadController threadController;

    private final DefaultTableModel channelModel = new DefaultTableModel(
            new Object[]{"Channel", "Current Programme", "Next Programme", "Time Left", "Status"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final DefaultTableModel scheduleModel = new DefaultTableModel(
            new Object[]{"Channel", "Programme", "Category", "Duration (sec)"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable channelTable = new JTable(channelModel);
    private final JTable scheduleTable = new JTable(scheduleModel);
    private final JComboBox<String> channelSelector = new JComboBox<>();
    private final JLabel message = new JLabel("Ready.");

    public MainFrame(ChannelManager channelManager, ScheduleManager scheduleManager,
                     ThreadController threadController) {
        super("TV Programme Scheduling and Broadcasting Simulator");
        this.channelManager = channelManager;
        this.scheduleManager = scheduleManager;
        this.threadController = threadController;

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1100, 650);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));

        JLabel title = new JLabel("TV Programme Scheduling and Broadcasting Simulator");
        title.setFont(new Font("Arial", Font.BOLD, 21));
        title.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        add(title, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        JPanel dashboard = new JPanel(new BorderLayout(6, 6));
        dashboard.add(new JScrollPane(channelTable), BorderLayout.CENTER);
        dashboard.add(createControls(), BorderLayout.SOUTH);
        tabs.addTab("Broadcast Dashboard", dashboard);
        tabs.addTab("Programme Timetable", new JScrollPane(scheduleTable));
        add(tabs, BorderLayout.CENTER);

        message.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        add(message, BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                threadController.stopAllChannels();
                threadController.joinAllThreadsAsync();
                dispose();
            }
        });

        new Timer(500, e -> refreshAll()).start();
    }

    private JPanel createControls() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton start = new JButton("Start All");
        JButton stop = new JButton("Stop All");
        JButton emergency = new JButton("Emergency Announcement");
        JButton delay = new JButton("Adjust Timetable");
        JButton add = new JButton("Add Programme");
        JButton edit = new JButton("Edit Programme");
        JButton delete = new JButton("Delete Programme");
        JButton advertisement = new JButton("Add Advertisement");

        panel.add(start);
        panel.add(stop);
        panel.add(new JLabel("Channel:"));
        panel.add(channelSelector);
        panel.add(emergency);
        panel.add(delay);
        panel.add(add);
        panel.add(edit);
        panel.add(delete);
        panel.add(advertisement);

        start.addActionListener(e -> {
            threadController.startAllChannels();
            setMessage("Broadcasting started.");
        });
        stop.addActionListener(e -> {
            threadController.stopAllChannels();
            setMessage("Stop requested.");
        });
        emergency.addActionListener(e -> emergencyAction());
        delay.addActionListener(e -> delayAction());
        add.addActionListener(e -> addProgrammeAction());
        edit.addActionListener(e -> editProgrammeAction());
        delete.addActionListener(e -> deleteProgrammeAction());
        advertisement.addActionListener(e -> addAdvertisementAction());
        return panel;
    }

    public void refreshAll() {
        channelModel.setRowCount(0);
        scheduleModel.setRowCount(0);
        String selected = (String) channelSelector.getSelectedItem();
        channelSelector.removeAllItems();

        for (Channel channel : channelManager.getAllChannels()) {
            channelSelector.addItem(channel.getId());
            Programme current = channel.getCurrentProgramme();
            Programme next = channel.getNextProgramme();
            channelModel.addRow(new Object[]{
                    channel.getName(),
                    current == null ? "-" : current.getTitle(),
                    next == null ? "-" : next.getTitle(),
                    channel.getRemainingSeconds() + " sec",
                    channel.getStatus()
            });
            for (Programme programme : channel.getProgrammesSnapshot()) {
                scheduleModel.addRow(new Object[]{
                        channel.getName(), programme.getTitle(),
                        programme.getCategory(), programme.getDurationSeconds()
                });
            }
        }
        if (selected != null) channelSelector.setSelectedItem(selected);
    }

    private Channel selectedChannel() {
        Object id = channelSelector.getSelectedItem();
        return id == null ? null : channelManager.findChannel(id.toString());
    }

    private void emergencyAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        String text = JOptionPane.showInputDialog(this, "Emergency message:", "Severe Weather Warning");
        if (text != null && !text.isBlank()) {
            threadController.startEmergency(channel, text, this);
            setMessage("Emergency announcement started on " + channel.getName());
        }
    }

    private void delayAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        String value = JOptionPane.showInputDialog(this, "Delay in seconds:", "5");
        if (value == null) return;
        try {
            int seconds = Integer.parseInt(value.trim());
            if (seconds <= 0) throw new NumberFormatException();
            threadController.adjustTimetable(channel, seconds);
            setMessage("Timetable adjustment started.");
        } catch (NumberFormatException ex) {
            showError("Enter a positive whole number.");
        }
    }

    private void addProgrammeAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        JTextField title = new JTextField();
        JTextField category = new JTextField("General");
        JTextField duration = new JTextField("10");
        Object[] fields = {"Title:", title, "Category:", category, "Duration (seconds):", duration};
        if (JOptionPane.showConfirmDialog(this, fields, "Add Programme",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            String error = scheduleManager.addProgramme(channel, title.getText().trim(),
                    category.getText().trim(), Integer.parseInt(duration.getText().trim()));
            if (error != null) showError(error);
            else setMessage("Programme added.");
            refreshAll();
        } catch (RuntimeException ex) {
            showError("Enter a title and a positive duration.");
        }
    }

    private void editProgrammeAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        String oldTitle = JOptionPane.showInputDialog(this, "Enter the exact programme title to edit:");
        if (oldTitle == null || oldTitle.isBlank()) return;
        JTextField newTitle = new JTextField(oldTitle);
        JTextField category = new JTextField("General");
        JTextField duration = new JTextField("10");
        Object[] fields = {"New title:", newTitle, "Category:", category, "Duration (seconds):", duration};
        if (JOptionPane.showConfirmDialog(this, fields, "Edit Programme",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            boolean updated = scheduleManager.updateProgramme(channel, oldTitle,
                    newTitle.getText().trim(), category.getText().trim(),
                    Integer.parseInt(duration.getText().trim()));
            setMessage(updated ? "Programme updated." : "Programme not found.");
            refreshAll();
        } catch (RuntimeException ex) {
            showError("Enter a valid title and positive duration.");
        }
    }

    private void deleteProgrammeAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        String title = JOptionPane.showInputDialog(this, "Enter the exact programme title to delete:");
        if (title == null || title.isBlank()) return;
        boolean deleted = scheduleManager.deleteProgramme(channel, title);
        setMessage(deleted ? "Programme deleted." : "Programme not found.");
        refreshAll();
    }

    private void addAdvertisementAction() {
        Channel channel = selectedChannel();
        if (channel == null) return;
        String title = JOptionPane.showInputDialog(this, "Advertisement title:");
        if (title == null || title.isBlank()) return;
        String duration = JOptionPane.showInputDialog(this, "Duration in seconds:", "5");
        if (duration == null) return;
        try {
            channel.addAdvertisement(new tvbroadcasting.model.Advertisement(
                    title.trim(), Integer.parseInt(duration.trim())));
            setMessage("Advertisement added.");
        } catch (RuntimeException ex) {
            showError("Enter a valid title and positive duration.");
        }
    }

    private void showError(String text) {
        JOptionPane.showMessageDialog(this, text, "Input Error", JOptionPane.ERROR_MESSAGE);
    }

    private void setMessage(String text) { message.setText(text); }
}
