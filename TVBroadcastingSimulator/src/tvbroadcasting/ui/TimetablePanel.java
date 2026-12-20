package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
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
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.Programme;

/** Programme timetable with add / edit / delete and schedule validation (Person 2). */
public class TimetablePanel extends JPanel {
    private static final String ALL = "All channels";
    private static final String[] CATEGORIES = {"News", "Movie", "Sports", "Entertainment", "Information",
            "Kids", "Documentary", "Drama", "Music"};

    private final MainFrame owner;
    private final ChannelManager channelManager;
    private final ScheduleManager scheduleManager;

    private final JComboBox<Object> filter = new JComboBox<>();
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Channel", "Programme", "Category", "Start", "End", "Duration", "Status", "Delay"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JLabel summary = Theme.label(" ", Font.PLAIN, 12f, Theme.MUTED);
    private final List<Programme> rowProgramme = new ArrayList<>();
    private final List<Channel> rowChannel = new ArrayList<>();
    private String lastSignature = "";
    private boolean updatingFilter;

    public TimetablePanel(MainFrame owner, ChannelManager channelManager, ScheduleManager scheduleManager) {
        this.owner = owner;
        this.channelManager = channelManager;
        this.scheduleManager = scheduleManager;
        setLayout(new BorderLayout(0, 12));
        setBorder(new EmptyBorder(16, 20, 8, 20));
        setOpaque(false);

        add(buildToolbar(), BorderLayout.NORTH);

        Theme.styleTable(table);
        int[] widths = {130, 210, 120, 90, 90, 90, 100, 70};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        Map<String, Color> statusColours = new LinkedHashMap<>();
        statusColours.put("ON AIR", Theme.GREEN);
        statusColours.put("NEXT", Theme.ACCENT);
        statusColours.put("UPCOMING", Theme.TEXT);
        statusColours.put("DONE", Theme.MUTED);
        statusColours.put("SKIPPED", Theme.AMBER);
        Theme.colourColumn(table, 6, statusColours);
        Map<String, Color> delayColours = new LinkedHashMap<>();
        delayColours.put("+", Theme.AMBER);
        Theme.colourColumn(table, 7, delayColours);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Theme.CARD);
        add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(summary, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        filter.addActionListener(e -> {
            if (!updatingFilter) {
                lastSignature = "";
                refresh();
            }
        });
        reloadChannels();
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        bar.add(Theme.label("Channel", Font.BOLD, 12f, Theme.MUTED));
        filter.setPreferredSize(new Dimension(190, 34));
        bar.add(filter);
        JButton add = Theme.button("Add Programme", Theme.GREEN);
        JButton edit = Theme.button("Edit", Theme.BLUE);
        JButton delete = Theme.button("Delete", Theme.RED);
        JButton check = Theme.button("Check Conflicts", Theme.PURPLE);
        JButton delay = Theme.button("Report Delay", Theme.AMBER);
        add.addActionListener(e -> addProgramme());
        edit.addActionListener(e -> editProgramme());
        delete.addActionListener(e -> deleteProgramme());
        check.addActionListener(e -> checkConflicts());
        delay.addActionListener(e -> reportDelay());
        for (JButton b : new JButton[]{add, edit, delete, check, delay}) bar.add(b);
        return bar;
    }

    // ------------------------------------------------------------------ data

    public void reloadChannels() {
        updatingFilter = true;
        Object selected = filter.getSelectedItem();
        filter.removeAllItems();
        filter.addItem(ALL);
        for (Channel channel : channelManager.getAllChannels()) filter.addItem(channel);
        if (selected != null) filter.setSelectedItem(selected);
        if (filter.getSelectedItem() == null) filter.setSelectedIndex(0);
        updatingFilter = false;
        lastSignature = "";
        refresh();
    }

    private List<Channel> visibleChannels() {
        Object selected = filter.getSelectedItem();
        if (selected instanceof Channel) return List.of((Channel) selected);
        return channelManager.getAllChannels();
    }

    public void refresh() {
        List<Channel> channels = visibleChannels();
        List<Object[]> rows = new ArrayList<>();
        List<Programme> programmes = new ArrayList<>();
        List<Channel> owners = new ArrayList<>();
        StringBuilder signature = new StringBuilder();
        for (Channel channel : channels) {
            for (Programme p : scheduleManager.getTimetable(channel)) {
                int delay = p.getTotalDelaySeconds();
                Object[] row = {channel.getName(), p.getTitle(), p.getCategory(), Programme.format(p.getStartTime()),
                        Programme.format(p.getEndTime()), p.getDurationSeconds() + " s",
                        channel.getProgrammeState(p).getLabel(), delay > 0 ? "+" + delay + "s" : "-"};
                rows.add(row);
                programmes.add(p);
                owners.add(channel);
                for (Object value : row) signature.append(value).append('|');
                signature.append('\n');
            }
        }
        String sig = signature.toString();
        if (sig.equals(lastSignature)) return;
        lastSignature = sig;

        Programme selected = selectedProgramme();
        model.setRowCount(0);
        rowProgramme.clear();
        rowChannel.clear();
        for (int i = 0; i < rows.size(); i++) {
            model.addRow(rows.get(i));
            rowProgramme.add(programmes.get(i));
            rowChannel.add(owners.get(i));
        }
        if (selected != null) {
            int index = rowProgramme.indexOf(selected);
            if (index >= 0) table.setRowSelectionInterval(index, index);
        }
        summary.setText("Parallel stream summary:  " + scheduleManager.getTimetableSummary(channels));
    }

    private Programme selectedProgramme() {
        int row = table.getSelectedRow();
        return row >= 0 && row < rowProgramme.size() ? rowProgramme.get(row) : null;
    }

    private Channel selectedChannel() {
        int row = table.getSelectedRow();
        if (row >= 0 && row < rowChannel.size()) return rowChannel.get(row);
        Object item = filter.getSelectedItem();
        return item instanceof Channel ? (Channel) item : null;
    }

    // ------------------------------------------------------------------ actions

    private void addProgramme() {
        Channel preset = selectedChannel();
        ProgrammeForm form = new ProgrammeForm(channelManager.getAllChannels(), preset, null);
        while (true) {
            if (!form.show(owner, "Add Programme")) return;
            Channel channel = form.channel();
            String error;
            try {
                error = scheduleManager.addProgramme(channel, form.title(), form.category(), form.duration(),
                        scheduleManager.parseStart(form.startText()));
            } catch (IllegalArgumentException e) {
                error = e.getMessage();
            }
            if (error == null) {
                owner.note("SCHEDULE", channel.getName() + ": programme \"" + form.title() + "\" added");
                lastSignature = "";
                owner.refreshAll();
                return;
            }
            owner.showError(error);
        }
    }

    private void editProgramme() {
        Programme programme = selectedProgramme();
        Channel channel = selectedChannel();
        if (programme == null || channel == null) {
            owner.showError("Select a programme in the table first.");
            return;
        }
        if (channel.isProgrammeLocked(programme)) {
            owner.showError("This programme is on air and cannot be edited.");
            return;
        }
        ProgrammeForm form = new ProgrammeForm(List.of(channel), channel, programme);
        while (true) {
            if (!form.show(owner, "Edit Programme")) return;
            String error;
            try {
                error = scheduleManager.updateProgramme(channel, programme, form.title(), form.category(),
                        form.duration(), scheduleManager.parseStart(form.startText()));
            } catch (IllegalArgumentException e) {
                error = e.getMessage();
            }
            if (error == null) {
                owner.note("SCHEDULE", channel.getName() + ": programme \"" + form.title() + "\" updated");
                lastSignature = "";
                owner.refreshAll();
                return;
            }
            owner.showError(error);
        }
    }

    private void deleteProgramme() {
        Programme programme = selectedProgramme();
        Channel channel = selectedChannel();
        if (programme == null || channel == null) {
            owner.showError("Select a programme in the table first.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(owner, "Delete \"" + programme.getTitle() + "\" from "
                + channel.getName() + "?", "Delete Programme", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        String error = scheduleManager.deleteProgramme(channel, programme);
        if (error != null) {
            owner.showError(error);
            return;
        }
        owner.note("SCHEDULE", channel.getName() + ": programme \"" + programme.getTitle() + "\" deleted");
        lastSignature = "";
        owner.refreshAll();
    }

    private void checkConflicts() {
        List<String> problems = scheduleManager.validateAllChannels(channelManager.getAllChannels());
        if (problems.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "No overlapping programmes were found on any channel.\n"
                    + "(Checked in parallel with parallelStream.)", "Schedule Check", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(owner, String.join("\n", problems), "Schedule Conflicts",
                    JOptionPane.WARNING_MESSAGE);
        }
        owner.note("SCHEDULE", "Schedule check finished: " + (problems.isEmpty() ? "no conflicts" : problems.size() + " conflict(s)"));
    }

    private void reportDelay() {
        Channel channel = selectedChannel();
        if (channel == null) {
            owner.showError("Choose a channel (filter) or select a programme first.");
            return;
        }
        owner.openDelayDialog(channel);
    }

    // ------------------------------------------------------------------ add / edit form

    private final class ProgrammeForm {
        private final JComboBox<Channel> channelBox = new JComboBox<>();
        private final JTextField titleField = new JTextField(22);
        private final JComboBox<String> categoryBox = new JComboBox<>(CATEGORIES);
        private final JSpinner durationSpinner = new JSpinner(new SpinnerNumberModel(20, 1, ScheduleManager.MAX_DURATION_SECONDS, 1));
        private final JTextField startField = new JTextField(10);
        private final JPanel panel = new JPanel(new GridBagLayout());

        ProgrammeForm(List<Channel> channels, Channel preset, Programme existing) {
            for (Channel channel : channels) channelBox.addItem(channel);
            if (preset != null) channelBox.setSelectedItem(preset);
            channelBox.setEnabled(existing == null);
            categoryBox.setEditable(true);
            if (existing != null) {
                titleField.setText(existing.getTitle());
                categoryBox.setSelectedItem(existing.getCategory());
                durationSpinner.setValue(existing.getDurationSeconds());
                startField.setText(Programme.format(existing.getStartTime()));
            }
            addRow(0, "Channel", channelBox);
            addRow(1, "Title", titleField);
            addRow(2, "Category", categoryBox);
            addRow(3, "Duration (seconds)", durationSpinner);
            addRow(4, "Start time (HH:mm:ss)", startField);
            JLabel hint = Theme.label(existing == null
                    ? "Leave the start time empty to place the programme after the last one."
                    : "The end time is calculated from the start time and the duration.",
                    Font.PLAIN, 11f, Theme.MUTED);
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.gridy = 5;
            c.gridwidth = 2;
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(8, 0, 0, 0);
            panel.add(hint, c);
        }

        private void addRow(int row, String label, java.awt.Component field) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.gridy = row;
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(4, 0, 4, 14);
            panel.add(Theme.label(label, Font.PLAIN, 12f, Theme.MUTED), c);
            c = new GridBagConstraints();
            c.gridx = 1;
            c.gridy = row;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(4, 0, 4, 0);
            panel.add(field, c);
        }

        boolean show(java.awt.Component parent, String heading) {
            return JOptionPane.showConfirmDialog(parent, panel, heading, JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
        }

        Channel channel() { return (Channel) channelBox.getSelectedItem(); }
        String title() { return titleField.getText().trim(); }
        String category() { return String.valueOf(categoryBox.getSelectedItem()).trim(); }
        int duration() { return (Integer) durationSpinner.getValue(); }
        String startText() { return startField.getText().trim(); }
    }
}
