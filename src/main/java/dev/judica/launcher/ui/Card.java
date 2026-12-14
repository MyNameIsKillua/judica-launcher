package dev.judica.launcher.ui;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;

/**
 * A panel in the game's "Schnittkante" style: dark plate with a cut top-right corner, a hairline edge, and a header band with two gold
 * slashes before the title in spaced capitals.
 */
public class Card extends JPanel {
    static final int CUT = 12;
    private final JPanel header;
    private final JLabel title;

    public Card(String titleText) {
        super(new BorderLayout());
        setOpaque(false);
        header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(12, 34, 8, 16));
        title = new JLabel(titleText);
        title.setFont(Theme.caps(11.5f, 0.16f));
        title.setForeground(Theme.GOLD);
        header.add(title, BorderLayout.WEST);
        super.add(header, BorderLayout.NORTH);
    }

    public void setTitle(String text) {
        title.setText(text);
    }

    /** Something small at the right end of the header (a status, a button). */
    public void setAccessory(JComponent c) {
        header.add(c, BorderLayout.EAST);
    }

    public void setBody(JComponent body) {
        body.setOpaque(false);
        if (body.getBorder() == null) body.setBorder(BorderFactory.createEmptyBorder(4, 16, 16, 16));
        super.add(body, BorderLayout.CENTER);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        Polygon plate = new Polygon(new int[]{0, w - CUT, w, w, 0}, new int[]{0, 0, CUT, h, h}, 5);
        g2.setColor(Theme.SURFACE);
        g2.fillPolygon(plate);
        g2.setColor(Theme.HAIRLINE);
        g2.setStroke(new BasicStroke(1f));
        g2.drawPolygon(new Polygon(new int[]{0, w - CUT - 1, w - 1, w - 1, 0}, new int[]{0, 0, CUT, h - 1, h - 1}, 5));
        // header band: gold slashes before the title, a short gold rule under it
        int y = header.getY() + header.getHeight() / 2;
        g2.setColor(Theme.GOLD);
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g2.drawLine(14, y + 5, 19, y - 5);
        g2.setColor(Theme.GOLD_DIM);
        g2.drawLine(20, y + 5, 25, y - 5);
        g2.setColor(Theme.HAIRLINE);
        g2.setStroke(new BasicStroke(1f));
        int ruleY = header.getY() + header.getHeight() - 1;
        g2.drawLine(14, ruleY, w - 14, ruleY);
        g2.setColor(Theme.GOLD_DIM);
        g2.fillRect(14, ruleY - 1, 36, 2);
        g2.dispose();
    }
}
