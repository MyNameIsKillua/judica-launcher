package dev.judica.launcher.ui;

import javax.swing.ButtonModel;
import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;

/** A button with cut corners (top-right and bottom-left), in three kinds: the gold main action, a plain one, and a red one. */
public class CutButton extends JButton {
    public enum Kind {PRIMARY, SECONDARY, DANGER}

    private static final int ARROW = 14;
    private final Kind kind;
    private final int cut;
    private boolean menuArrow;

    public CutButton(String text, Kind kind) {
        super(text);
        this.kind = kind;
        this.cut = kind == Kind.PRIMARY ? 12 : 7;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFont(kind == Kind.PRIMARY ? Theme.caps(14f, 0.14f) : Theme.strong(12.5f));
    }

    /** A small painted triangle after the text, for a button that opens a menu (no font glyph: Segoe UI has none for it). */
    public CutButton withMenuArrow() {
        menuArrow = true;
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        if (isPreferredSizeSet()) return super.getPreferredSize();
        FontMetrics fm = getFontMetrics(getFont());
        int w = fm.stringWidth(getText()) + (kind == Kind.PRIMARY ? 56 : 30) + (menuArrow ? ARROW : 0);
        return new Dimension(w, kind == Kind.PRIMARY ? 50 : 32);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        int w = getWidth();
        int h = getHeight();
        ButtonModel m = getModel();
        boolean on = isEnabled();
        boolean hover = on && m.isRollover();
        boolean pressed = on && m.isPressed();
        Polygon shape = new Polygon(new int[]{0, w - cut, w, w, cut, 0}, new int[]{0, 0, cut, h, h, h - cut}, 6);
        Color fill;
        Color edge;
        Color text;
        switch (kind) {
            case PRIMARY -> {
                fill = !on ? Theme.GRAPHITE : pressed ? Theme.GOLD_DIM : hover ? Theme.GOLD_BRIGHT : Theme.GOLD;
                edge = !on ? Theme.HAIRLINE : Theme.GOLD_BRIGHT;
                text = !on ? Theme.MUTED : Theme.INK;
            }
            case DANGER -> {
                fill = !on ? Theme.SURFACE_2 : pressed ? Theme.DANGER_DIM : hover ? Theme.alpha(Theme.RED, 60) : Theme.alpha(Theme.RED, 28);
                edge = !on ? Theme.HAIRLINE : Theme.RED;
                text = !on ? Theme.MUTED : Theme.SILVER;
            }
            default -> {
                fill = !on ? Theme.SURFACE : pressed ? Theme.GRAPHITE : hover ? Theme.GRAPHITE : Theme.SURFACE_2;
                edge = !on ? Theme.GRAPHITE : hover ? Theme.GOLD_DIM : Theme.HAIRLINE;
                text = !on ? Theme.HIGHLIGHT : hover ? Theme.GOLD_BRIGHT : Theme.SILVER;
            }
        }
        g2.setColor(fill);
        g2.fillPolygon(shape);
        g2.setColor(edge);
        g2.setStroke(new BasicStroke(1f));
        g2.drawPolygon(new Polygon(new int[]{0, w - cut - 1, w - 1, w - 1, cut, 0}, new int[]{0, 0, cut, h - 1, h - 1, h - cut - 1}, 6));
        if (isFocusOwner() && on) {
            g2.setColor(kind == Kind.PRIMARY ? Theme.INK : Theme.GOLD);
            g2.drawLine(cut + 4, h - 4, w - cut - 4, h - 4);
        }
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        int textW = fm.stringWidth(getText());
        int tx = (w - textW - (menuArrow ? ARROW : 0)) / 2;
        int ty = (h - fm.getHeight()) / 2 + fm.getAscent();
        g2.setColor(text);
        g2.drawString(getText(), tx, ty);
        if (menuArrow) {
            int ax = tx + textW + 7;
            int ay = h / 2 - 1;
            g2.fillPolygon(new int[]{ax, ax + 8, ax + 4}, new int[]{ay - 2, ay - 2, ay + 3}, 3);
        }
        g2.dispose();
    }
}
