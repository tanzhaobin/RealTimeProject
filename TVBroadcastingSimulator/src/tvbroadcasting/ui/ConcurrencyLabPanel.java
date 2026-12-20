package tvbroadcasting.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import tvbroadcasting.manager.ChannelManager;
import tvbroadcasting.manager.ScheduleManager;
import tvbroadcasting.model.Channel;
import tvbroadcasting.service.ConcurrentTesting;
import tvbroadcasting.service.ThreadController;

/** Concurrency Lab: runs the automated tests and the lock / parallel-stream demos (Person 5). */
public class ConcurrencyLabPanel extends JPanel {
    private final MainFrame owner;
    private final ChannelManager channelManager;
    private final ScheduleManager scheduleManager;
    private final ThreadController threadController;
    private final JTextArea output = new JTextArea();
    private final JButton runAll = Theme.button("Run All Tests", Theme.GREEN);
    private volatile boolean busy;

    public ConcurrencyLabPanel(MainFrame owner, ChannelManager channelManager, ScheduleManager scheduleManager,
                               ThreadController threadController) {
        this.owner = owner;
        this.channelManager = channelManager;
        this.scheduleManager = scheduleManager;
        this.threadController = threadController;
        setLayout(new BorderLayout(0, 12));
        setBorder(new EmptyBorder(16, 20, 8, 20));
        setOpaque(false);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        JButton tryLock = Theme.button("Demo tryLock()", Theme.BLUE);
        JButton parallel = Theme.button("Demo Parallel Streams", Theme.PURPLE);
        JButton clear = Theme.button("Clear", Theme.GRAY);
        runAll.addActionListener(e -> runTests());
        tryLock.addActionListener(e -> {
            for (Channel c : channelManager.getAllChannels()) {
                boolean ok = threadController.demonstrateTryLock(c);
                append("tryLock on " + c.getName() + ": " + (ok ? "acquired and released" : "busy"));
            }
        });
        parallel.addActionListener(e -> {
            for (Channel c : channelManager.getAllChannels()) append(scheduleManager.getParallelScheduleSummary(c));
            append(threadController.getConcurrencyManager().getStatistics());
        });
        clear.addActionListener(e -> output.setText(""));
        bar.add(runAll);
        bar.add(tryLock);
        bar.add(parallel);
        bar.add(clear);
        add(bar, BorderLayout.NORTH);

        output.setEditable(false);
        output.setFont(Theme.mono(java.awt.Font.PLAIN, 12f));
        output.setBackground(Theme.CARD);
        output.setForeground(Theme.TEXT);
        output.setText("Press \"Run All Tests\" (takes about 40 seconds). The tests use their own temporary channels,\n"
                + "so the dashboard channels are not affected.\n");
        JScrollPane scroll = new JScrollPane(output);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        add(scroll, BorderLayout.CENTER);
    }

    private void append(String text) {
        SwingUtilities.invokeLater(() -> {
            output.append(text + "\n");
            output.setCaretPosition(output.getDocument().getLength());
        });
    }

    private void runTests() {
        if (busy) return;
        busy = true;
        runAll.setEnabled(false);
        output.setText("");
        Thread thread = new Thread(() -> {
            ConcurrentTesting tests = new ConcurrentTesting(this::append);
            tests.runAll();
            busy = false;
            SwingUtilities.invokeLater(() -> {
                runAll.setEnabled(true);
                owner.setMessage("Concurrency tests finished: " + tests.getPassed() + " passed, " + tests.getFailed() + " failed.");
            });
        }, "Concurrency-Tests");
        thread.setDaemon(true);
        thread.start();
    }
}
