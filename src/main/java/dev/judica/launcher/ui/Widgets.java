package dev.judica.launcher.ui;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;

/** Small painted parts of the window: the progress line and the memory picker. */
public final class Widgets {
    private Widgets() {
    }

    /** A thin progress bar with a gold fill; {@code -1} hides the fill. */
    public static final class ProgressLine extends JComponent {
        private double value = -1;

        public ProgressLine() {
            setPreferredSize(new Dimension(100, 6));
        }

        public void setValue(double v) {
            value = v;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            int w = getWidth();
            int h = getHeight();
            g2.setColor(Theme.GRAPHITE);
            g2.fillRect(0, 0, w, h);
            if (value >= 0) {
                int fw = (int) Math.round(w * Math.min(1, value));
                g2.setColor(Theme.GOLD);
                g2.fillRect(0, 0, fw, h);
                g2.setColor(Theme.GOLD_BRIGHT);
                g2.fillRect(Math.max(0, fw - 3), 0, Math.min(3, fw), h);
            }
            g2.dispose();
        }
    }

    /** A row of choices (e.g. 3, 4, 6, 8 GB) with cut corners; the chosen one is gold. */
    public static final class Picker extends JComponent {
        private final int[] values;
        private final String unit;
        private int selected;
        private int hover = -1;
        private IntConsumer onChange = v -> { };

        public Picker(int[] values, String unit, int initial) {
            this.values = values.clone();
            this.unit = unit;
            this.selected = initial;
            setPreferredSize(new Dimension(values.length * 70, 32));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int i = index(e.getX());
                    if (i != hover) {
                        hover = i;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (!isEnabled()) return;
                    int i = index(e.getX());
                    if (i >= 0 && Picker.this.values[i] != selected) {
                        selected = Picker.this.values[i];
                        repaint();
                        onChange.accept(selected);
                    }
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        public void onChange(IntConsumer c) {
            onChange = c;
        }

        public int value() {
            return selected;
        }

        private int index(int x) {
            int cell = getWidth() / values.length;
            int i = cell == 0 ? -1 : x / cell;
            return i >= 0 && i < values.length ? i : -1;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            int gap = 6;
            int cellW = (getWidth() - gap * (values.length - 1)) / values.length;
            int h = getHeight();
            int cut = 6;
            g2.setFont(Theme.caps(11.5f, 0.12f));
            FontMetrics fm = g2.getFontMetrics();
            for (int i = 0; i < values.length; i++) {
                int x = i * (cellW + gap);
                boolean on = values[i] == selected;
                Polygon shape = new Polygon(new int[]{x, x + cellW - cut, x + cellW, x + cellW, x + cut, x},
                        new int[]{0, 0, cut, h, h, h - cut}, 6);
                g2.setColor(on ? Theme.alpha(Theme.GOLD, 40) : i == hover ? Theme.GRAPHITE : Theme.SURFACE_2);
                g2.fillPolygon(shape);
                g2.setColor(on ? Theme.GOLD : i == hover ? Theme.GOLD_DIM : Theme.HAIRLINE);
                g2.setStroke(new BasicStroke(1f));
                g2.drawPolygon(new Polygon(new int[]{x, x + cellW - cut - 1, x + cellW - 1, x + cellW - 1, x + cut, x},
                        new int[]{0, 0, cut, h - 1, h - 1, h - cut - 1}, 6));
                String text = values[i] + " " + unit;
                g2.setColor(on ? Theme.GOLD_BRIGHT : Theme.TEXT);
                g2.drawString(text, x + (cellW - fm.stringWidth(text)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
            }
            g2.dispose();
        }
    }
}
