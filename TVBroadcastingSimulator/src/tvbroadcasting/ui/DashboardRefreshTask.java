package tvbroadcasting.ui;

import javax.swing.SwingUtilities;

/**
 * Runnable that keeps the dashboard up to date (Person 1).
 * It runs in its own thread, sleeps between updates and asks the Swing thread to redraw.
 */
public class DashboardRefreshTask implements Runnable {
    private final Runnable refresh;
    private final long intervalMillis;
    private volatile boolean running = true;
    private Thread thread;

    public DashboardRefreshTask(Runnable refresh, long intervalMillis) {
        this.refresh = refresh;
        this.intervalMillis = intervalMillis;
    }

    public void start() {
        thread = new Thread(this, "Dashboard-Refresh");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) thread.interrupt();
    }

    @Override
    public void run() {
        while (running) {
            try {
                Thread.sleep(intervalMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            SwingUtilities.invokeLater(refresh);
        }
    }
}
