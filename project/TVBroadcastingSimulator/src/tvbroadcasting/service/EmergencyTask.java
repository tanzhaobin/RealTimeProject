package tvbroadcasting.service;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import tvbroadcasting.model.Channel;

public class EmergencyTask implements Runnable {
    private final Channel channel;
    private final String announcement;
    private final Runnable uiRefresh;
    private final java.awt.Component parent;

    public EmergencyTask(Channel channel, String announcement, Runnable uiRefresh,
                         java.awt.Component parent) {
        this.channel = channel;
        this.announcement = announcement;
        this.uiRefresh = uiRefresh;
        this.parent = parent;
    }

    @Override
    public void run() {
        channel.beginEmergency();
        SwingUtilities.invokeLater(uiRefresh);
        System.out.println("[EMERGENCY] " + channel.getName() + ": " + announcement);
        try {
            // Five seconds is used to make the emergency easy to demonstrate.
            Thread.sleep(5000);
            final int[] choice = {0};
            SwingUtilities.invokeAndWait(() -> choice[0] = JOptionPane.showOptionDialog(
                    parent,
                    "Emergency announcement finished. What should happen to the interrupted programme?",
                    "Emergency Completed", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, new Object[]{"Resume programme", "Skip programme"}, "Resume programme"));
            channel.finishEmergency(choice[0] == 1);
            SwingUtilities.invokeLater(uiRefresh);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            channel.finishEmergency(false);
        } catch (Exception e) {
            channel.finishEmergency(false);
        }
    }
}
