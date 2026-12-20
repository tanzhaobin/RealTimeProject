package tvbroadcasting.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import tvbroadcasting.model.ChannelStatus;
import tvbroadcasting.model.EmergencyAlert;

/** Colours, fonts and small custom Swing components used by the whole interface. */
public final class Theme {
    private Theme() {}

    public static final Color BG = new Color(0x0B1220);
    public static final Color SURFACE = new Color(0x111A2E);
    public static final Color CARD = new Color(0x182238);
    public static final Color CARD_LIGHT = new Color(0x1F2B45);
    public static final Color BORDER = new Color(0x2A3858);
    public static final Color TEXT = new Color(0xE8EEF9);
    public static final Color MUTED = new Color(0x8D9CBB);
    public static final Color ACCENT = new Color(0x38BDF8);
    public static final Color GREEN = new Color(0x22C55E);
    public static final Color AMBER = new Color(0xF59E0B);
    public static final Color RED = new Color(0xEF4444);
    public static final Color PURPLE = new Color(0xA78BFA);
    public static final Color BLUE = new Color(0x3B82F6);
    public static final Color TEAL = new Color(0x14B8A6);
    public static final Color GRAY = new Color(0x64748B);
    public static final Color SELECTION = new Color(0x2B4A78);

    private static final String FONT_FAMILY = pickFont();

    private static String pickFont() {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String name : new String[]{"Segoe UI", "Inter", "Helvetica Neue", "SF Pro Text", "Ubuntu", "Noto Sans", "Open Sans"}) {
            if (available.contains(name)) return name;
        }
        return Font.SANS_SERIF;
    }

    public static Font font(int style, float size) {
        return new Font(FONT_FAMILY, style, 12).deriveFont(style, size);
    }

    public static Font mono(int style, float size) {
        return new Font(Font.MONOSPACED, style, 12).deriveFont(style, size);
    }

    // ------------------------------------------------------------------ look and feel

    public static void install() {
        UIManager.put("control", SURFACE);
        UIManager.put("info", CARD_LIGHT);
        UIManager.put("nimbusBase", new Color(0x23355C));
        UIManager.put("nimbusBlueGrey", new Color(0x2A3858));
        UIManager.put("nimbusLightBackground", CARD);
        UIManager.put("nimbusFocus", ACCENT);
        UIManager.put("nimbusSelectionBackground", SELECTION);
        UIManager.put("nimbusSelectedText", Color.WHITE);
        UIManager.put("nimbusDisabledText", MUTED);
        UIManager.put("nimbusOrange", AMBER);
        UIManager.put("text", TEXT);
        UIManager.put("defaultFont", font(Font.PLAIN, 13f));
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
            // the default look and feel is still usable
        }
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("Panel.background", SURFACE);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("ToolTip.background", CARD_LIGHT);
        UIManager.put("ToolTip.foreground", TEXT);
    }

    // ------------------------------------------------------------------ colours for domain values

    public static Color statusColor(ChannelStatus status) {
        switch (status) {
            case BROADCASTING: return GREEN;
            case ADVERTISEMENT: return PURPLE;
            case STANDBY: return BLUE;
            case PAUSED: return AMBER;
            case EMERGENCY: return RED;
            case COMPLETED: return TEAL;
            default: return GRAY;
        }
    }

    public static Color severityColor(EmergencyAlert.Severity severity) {
        switch (severity) {
            case CRITICAL: return RED;
            case WARNING: return AMBER;
            default: return BLUE;
        }
    }

    public static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    // ------------------------------------------------------------------ factories

    public static JLabel label(String text, int style, float size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font(style, size));
        label.setForeground(color);
        return label;
    }

    public static JButton button(String text, Color base) {
        return new RoundButton(text, base);
    }

    public static void styleTable(JTable table) {
        table.setBackground(CARD);
        table.setForeground(TEXT);
        table.setGridColor(BORDER);
        table.setRowHeight(32);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(SELECTION);
        table.setSelectionForeground(Color.WHITE);
        table.setFillsViewportHeight(true);
        table.setFont(font(Font.PLAIN, 13f));
        table.setDefaultRenderer(Object.class, new CellRenderer());
        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(100, 34));
        header.setDefaultRenderer(new HeaderRenderer());
    }

    /** Colours the text of a column (for example the status) according to its value. */
    public static void colourColumn(JTable table, int column, Map<String, Color> colours) {
        table.getColumnModel().getColumn(column).setCellRenderer(new CellRenderer(colours));
    }

    // ------------------------------------------------------------------ table renderers

    static final class CellRenderer extends DefaultTableCellRenderer {
        private final Map<String, Color> colours;

        CellRenderer() { this(null); }

        CellRenderer(Map<String, Color> colours) {
            this.colours = colours;
            setBorder(new EmptyBorder(0, 10, 0, 10));
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            setBorder(new EmptyBorder(0, 10, 0, 10));
            setFont(table.getFont());
            setBackground(selected ? SELECTION : (row % 2 == 0 ? CARD : new Color(0x1B2740)));
            Color colour = TEXT;
            if (colours != null && value != null) {
                String text = value.toString().toUpperCase();
                for (Map.Entry<String, Color> entry : colours.entrySet()) {
                    if (text.startsWith(entry.getKey())) {
                        colour = entry.getValue();
                        setFont(table.getFont().deriveFont(Font.BOLD));
                        break;
                    }
                }
            }
            setForeground(selected ? Color.WHITE : colour);
            return this;
        }
    }

    static final class HeaderRenderer extends DefaultTableCellRenderer {
        HeaderRenderer() {
            setHorizontalAlignment(SwingConstants.LEFT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            setText(value == null ? "" : value.toString().toUpperCase());
            setBackground(SURFACE);
            setForeground(MUTED);
            setFont(font(Font.BOLD, 11f));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER), new EmptyBorder(0, 10, 0, 10)));
            return this;
        }
    }

    // ------------------------------------------------------------------ custom components

    /** Flat rounded button that works the same in every look and feel. */
    public static final class RoundButton extends JButton {
        private Color base;

        RoundButton(String text, Color base) {
            super(text);
            this.base = base;
            setUI(new BasicButtonUI());
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setFont(font(Font.BOLD, 12f));
            setBorder(new EmptyBorder(8, 14, 8, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        public void setBase(Color base) {
            this.base = base;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill;
            if (!isEnabled()) fill = new Color(0x2A3550);
            else if (getModel().isPressed()) fill = base.darker();
            else if (getModel().isRollover()) fill = base.brighter();
            else fill = base;
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 10, 10));
            g2.dispose();
            setForeground(isEnabled() ? Color.WHITE : MUTED);
            super.paintComponent(g);
        }
    }

    /** Panel with a rounded filled background and an optional border. */
    public static class RoundPanel extends JPanel {
        private Color fill;
        private Color outline;
        private final int arc;

        public RoundPanel(Color fill, Color outline, int arc) {
            this.fill = fill;
            this.outline = outline;
            this.arc = arc;
            setOpaque(false);
        }

        public void setColors(Color fill, Color outline) {
            this.fill = fill;
            this.outline = outline;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, arc, arc));
            if (outline != null) {
                g2.setColor(outline);
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2, getHeight() - 2, arc, arc));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Small coloured label such as BROADCASTING or CRITICAL. */
    public static final class Pill extends JLabel {
        private Color colour;

        public Pill(String text, Color colour) {
            super(text, SwingConstants.CENTER);
            this.colour = colour;
            setFont(font(Font.BOLD, 11f));
            setForeground(Color.WHITE);
            setBorder(new EmptyBorder(4, 12, 4, 12));
            setOpaque(false);
        }

        public void setColour(Color colour) {
            if (!colour.equals(this.colour)) {
                this.colour = colour;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(colour);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Thin progress bar. */
    public static final class Bar extends JComponent {
        private double value;
        private Color colour = GREEN;
        private final Color track = new Color(0x0E1628);

        public Bar() { setPreferredSize(new Dimension(100, 8)); }

        public void set(double value, Color colour) {
            double clamped = Math.max(0, Math.min(1, value));
            if (clamped != this.value || !colour.equals(this.colour)) {
                this.value = clamped;
                this.colour = colour;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int h = getHeight();
            g2.setColor(track);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), h, h, h));
            g2.setColor(colour);
            int w = (int) Math.round(getWidth() * value);
            if (w > 0) g2.fill(new RoundRectangle2D.Float(0, 0, Math.max(w, h), h, h, h));
            g2.dispose();
        }
    }

    /** Warning triangle icon drawn with Java2D (no font symbols needed). */
    public static final class WarningIcon extends JComponent {
        private Color colour = Color.WHITE;

        public WarningIcon(int size) { setPreferredSize(new Dimension(size, size)); }

        public void setColour(Color colour) {
            this.colour = colour;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int[] xs = {w / 2, w - 2, 2};
            int[] ys = {2, h - 3, h - 3};
            g2.setColor(colour);
            g2.fillPolygon(xs, ys, 3);
            g2.setColor(RED.darker().darker());
            g2.setFont(font(Font.BOLD, h * 0.55f));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString("!", (w - fm.stringWidth("!")) / 2, h - 6);
            g2.dispose();
        }
    }
}
