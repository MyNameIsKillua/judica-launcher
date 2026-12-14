package dev.judica.launcher.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Pantheon's eye (the main menu's symbol, D-046), drawn by code: the launcher's window and EXE icon. */
public final class EyePainter {
    private EyePainter() {
    }

    /** The eye on a dark square plate with a cut corner, {@code size} pixels. */
    public static BufferedImage icon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float s = size;
        float cut = s * 0.22f;
        Path2D plate = new Path2D.Float();
        plate.moveTo(0, 0);
        plate.lineTo(s - cut, 0);
        plate.lineTo(s, cut);
        plate.lineTo(s, s);
        plate.lineTo(0, s);
        plate.closePath();
        g.setColor(Theme.INK);
        g.fill(plate);
        if (size >= 32) {
            g.setColor(Theme.GOLD_DIM);
            g.setStroke(new BasicStroke(Math.max(1f, s / 64f)));
            g.draw(plate);
        }
        eye(g, s / 2f, s / 2f, s * 0.86f, Theme.GOLD, Theme.GOLD_BRIGHT, size >= 48);
        g.dispose();
        return img;
    }

    /** Images for the window (the system picks the size). */
    public static List<BufferedImage> windowIcons() {
        List<BufferedImage> out = new ArrayList<>();
        for (int s : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) out.add(icon(s));
        return out;
    }

    /** The almond eye centred at (cx, cy), {@code w} wide. */
    public static void eye(Graphics2D g, float cx, float cy, float w, Color line, Color bright, boolean rays) {
        float hw = w / 2f;
        float hh = w * 0.19f;
        float stroke = Math.max(1.2f, w / 22f);
        Path2D almond = new Path2D.Float();
        almond.moveTo(cx - hw, cy);
        almond.quadTo(cx, cy - hh * 2f, cx + hw, cy);
        almond.quadTo(cx, cy + hh * 2f, cx - hw, cy);
        almond.closePath();
        if (rays) {
            g.setColor(Theme.alpha(line, 110));
            g.setStroke(new BasicStroke(Math.max(1f, stroke * 0.5f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = -2; i <= 2; i++) {
                double a = Math.toRadians(-90 + i * 24);
                float r1 = hh * 1.55f;
                float r2 = hh * (i == 0 ? 2.25f : 1.95f);
                g.drawLine(Math.round(cx + (float) Math.cos(a) * r1), Math.round(cy + (float) Math.sin(a) * r1),
                        Math.round(cx + (float) Math.cos(a) * r2), Math.round(cy + (float) Math.sin(a) * r2));
            }
        }
        g.setColor(new Color(0x07080A));
        g.fill(almond);
        float ir = hh * 0.95f;
        g.setColor(line);
        g.fill(new Ellipse2D.Float(cx - ir, cy - ir, ir * 2, ir * 2));
        float pr = ir * 0.52f;
        g.setColor(Theme.INK);
        g.fill(new Ellipse2D.Float(cx - pr, cy - pr, pr * 2, pr * 2));
        float glint = Math.max(1f, ir * 0.22f);
        g.setColor(bright);
        g.fill(new Ellipse2D.Float(cx + pr * 0.25f, cy - pr * 0.95f, glint, glint));
        g.setColor(line);
        g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(almond);
    }
}
