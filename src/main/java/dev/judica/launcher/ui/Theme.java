package dev.judica.launcher.ui;

import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.TextAttribute;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The launcher's look: the palette of the game's UI ({@code UiTheme}: obsidian, graphite, gold, silver; D-045 "Schnittkante"),
 * Segoe UI for text, a monospace font for logs. No look-and-feel library: everything is painted here.
 */
public final class Theme {
    public static final Color BG = new Color(0x0D0F12);
    public static final Color SURFACE = new Color(0x14171C);
    public static final Color SURFACE_2 = new Color(0x1A1E24);
    public static final Color GRAPHITE = new Color(0x21262D);
    public static final Color HAIRLINE = new Color(0x343B45);
    public static final Color HIGHLIGHT = new Color(0x4A525E);
    public static final Color GOLD = new Color(0xC5A46D);
    public static final Color GOLD_BRIGHT = new Color(0xE6CB92);
    public static final Color GOLD_DIM = new Color(0x7A6741);
    public static final Color SILVER = new Color(0xDADDE2);
    public static final Color TEXT = new Color(0xC3C8CF);
    public static final Color MUTED = new Color(0x8D949E);
    public static final Color RED = new Color(0xD4565C);
    public static final Color DANGER_DIM = new Color(0x6B2A2F);
    public static final Color STEEL = new Color(0x8FA9BC);
    public static final Color GREEN = new Color(0x7FB08A);
    public static final Color CONSOLE = new Color(0x0A0C0F);
    public static final Color INK = new Color(0x101216);

    private static final Set<String> FAMILIES = new HashSet<>();
    private static String ui = Font.SANS_SERIF;
    private static String uiStrong = Font.SANS_SERIF;
    private static String mono = Font.MONOSPACED;

    private Theme() {
    }

    public static void install() {
        if (!GraphicsEnvironment.isHeadless() || FAMILIES.isEmpty()) {
            FAMILIES.addAll(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        }
        ui = pick("Segoe UI", "Dialog");
        uiStrong = pick("Segoe UI Semibold", ui);
        mono = pick("Cascadia Mono", pick("Consolas", Font.MONOSPACED));
        UIManager.put("Panel.background", new ColorUIResource(BG));
        UIManager.put("OptionPane.background", new ColorUIResource(SURFACE));
        UIManager.put("OptionPane.messageForeground", new ColorUIResource(SILVER));
        UIManager.put("ToolTip.background", new ColorUIResource(GRAPHITE));
        UIManager.put("ToolTip.foreground", new ColorUIResource(SILVER));
        UIManager.put("ToolTip.border", javax.swing.BorderFactory.createLineBorder(HAIRLINE));
        UIManager.put("ToolTip.font", font(12));
        UIManager.put("PopupMenu.background", new ColorUIResource(SURFACE_2));
        UIManager.put("PopupMenu.border", javax.swing.BorderFactory.createLineBorder(HAIRLINE));
        UIManager.put("MenuItem.background", new ColorUIResource(SURFACE_2));
        UIManager.put("MenuItem.foreground", new ColorUIResource(SILVER));
        UIManager.put("MenuItem.selectionBackground", new ColorUIResource(GRAPHITE));
        UIManager.put("MenuItem.selectionForeground", new ColorUIResource(GOLD_BRIGHT));
        UIManager.put("MenuItem.font", font(13));
        UIManager.put("Button.background", new ColorUIResource(GRAPHITE));
        UIManager.put("Button.foreground", new ColorUIResource(SILVER));
    }

    private static String pick(String wanted, String fallback) {
        return FAMILIES.isEmpty() || FAMILIES.contains(wanted) ? wanted : fallback;
    }

    public static Font font(float size) {
        return new Font(ui, Font.PLAIN, 1).deriveFont(size);
    }

    public static Font strong(float size) {
        return new Font(uiStrong, uiStrong.equals(ui) ? Font.BOLD : Font.PLAIN, 1).deriveFont(size);
    }

    public static Font bold(float size) {
        return new Font(ui, Font.BOLD, 1).deriveFont(size);
    }

    /** Capitals with wide spacing, like the headers of the game's panels. */
    public static Font caps(float size, float tracking) {
        return strong(size).deriveFont(Map.of(TextAttribute.TRACKING, tracking));
    }

    public static Font mono(float size) {
        return new Font(mono, Font.PLAIN, 1).deriveFont(size);
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }
}
