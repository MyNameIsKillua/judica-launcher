package dev.judica.launcher.ui;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** One line of the status card: a coloured dot, a small label in capitals, a main text and a muted second line. */
public class StatusRow extends JPanel {
    private final Dot dot = new Dot();
    private final JLabel main = new JLabel(" ");
    private final JLabel detail = new JLabel(" ");

    public StatusRow(String label) {
        super(new BorderLayout(10, 0));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.caps(10f, 0.14f));
        caption.setForeground(Theme.MUTED);
        main.setFont(Theme.strong(13.5f));
        main.setForeground(Theme.SILVER);
        detail.setFont(Theme.font(12f));
        detail.setForeground(Theme.MUTED);
        JPanel text = new JPanel(new BorderLayout(0, 1));
        text.setOpaque(false);
        text.add(caption, BorderLayout.NORTH);
        text.add(main, BorderLayout.CENTER);
        text.add(detail, BorderLayout.SOUTH);
        JPanel dotBox = new JPanel(new BorderLayout());
        dotBox.setOpaque(false);
        dotBox.setBorder(BorderFactory.createEmptyBorder(17, 0, 0, 0));
        dotBox.add(dot, BorderLayout.NORTH);
        add(dotBox, BorderLayout.WEST);
        add(text, BorderLayout.CENTER);
    }

    public void set(Color color, String mainText, String detailText, String tooltip) {
        dot.color = color;
        dot.repaint();
        main.setText(mainText == null || mainText.isBlank() ? " " : mainText);
        detail.setText(detailText == null || detailText.isBlank() ? " " : detailText);
        setToolTipText(tooltip);
        main.setToolTipText(tooltip);
        detail.setToolTipText(tooltip);
    }

    public String mainText() {
        return main.getText();
    }

    public String detailText() {
        return detail.getText();
    }

    static final class Dot extends JComponent {
        Color color = Theme.HIGHLIGHT;

        Dot() {
            setPreferredSize(new Dimension(10, 10));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Theme.alpha(color, 50));
            g2.fillOval(0, 0, 10, 10);
            g2.setColor(color);
            g2.fillOval(2, 2, 6, 6);
            g2.dispose();
        }
    }
}
