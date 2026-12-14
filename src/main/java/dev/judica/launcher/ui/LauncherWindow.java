package dev.judica.launcher.ui;

import dev.judica.launcher.Env;
import dev.judica.launcher.Http;
import dev.judica.launcher.Installer;
import dev.judica.launcher.Manifest;
import dev.judica.launcher.ServerPing;
import dev.judica.launcher.Updater;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** The player's window: one big SPIELEN button, the state of everything it needs, and a log. */
public final class LauncherWindow {
    private static final int[] RAM = {3, 4, 6, 8};
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Env env;
    private final Http http = new Http(Env.VERSION);
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> daemon(r, "judica-install"));
    private final ExecutorService checker = Executors.newSingleThreadExecutor(r -> daemon(r, "judica-status"));
    private final AtomicBoolean checking = new AtomicBoolean();
    private final Properties settings;

    private final JFrame frame = new JFrame("Judica: Trial of Gods - Launcher");
    private final JLabel version = new JLabel("…");
    private final JLabel versionDetail = new JLabel("Launcher " + Env.VERSION);
    private final JLabel serverName = new JLabel("Judica: Trial of Gods");
    private final JLabel serverAddress = new JLabel(" ");
    private final Widgets.Picker ram;
    private final CutButton play = new CutButton("SPIELEN", CutButton.Kind.PRIMARY);
    private final Widgets.ProgressLine progress = new Widgets.ProgressLine();
    private final JLabel stepText = new JLabel(" ");
    private final StatusRow rowServer = new StatusRow("SERVER");
    private final StatusRow rowTailscale = new StatusRow("TAILSCALE (PRIVATES NETZ)");
    private final StatusRow rowMinecraft = new StatusRow("MINECRAFT LAUNCHER");
    private final StatusRow rowFiles = new StatusRow("SPIELDATEIEN");
    private final StatusRow rowLauncher = new StatusRow("LAUNCHER");
    private final JTextArea log = new JTextArea();

    private volatile Manifest manifest;
    private volatile boolean busy;

    public LauncherWindow(Env env) {
        this.env = env;
        this.settings = env.loadSettings();
        int savedRam = 4;
        try {
            savedRam = Integer.parseInt(settings.getProperty("ram", "4"));
        } catch (NumberFormatException ignored) {
            // default
        }
        this.ram = new Widgets.Picker(RAM, "GB", savedRam);
        ram.onChange(v -> {
            settings.setProperty("ram", Integer.toString(v));
            try {
                env.saveSettings(settings);
            } catch (IOException e) {
                append("Einstellung nicht gespeichert: " + e.getMessage());
            }
        });
        build();
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    public JFrame frame() {
        return frame;
    }

    // --- layout ------------------------------------------------------------------------------------------------------------

    private void build() {
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setIconImages(EyePainter.windowIcons());
        JPanel root = new JPanel(new BorderLayout(0, 18));
        root.setBackground(Theme.BG);
        root.setBorder(BorderFactory.createEmptyBorder(0, 18, 18, 18));
        root.add(header(), BorderLayout.NORTH);

        JPanel columns = new JPanel(new GridBagLayout());
        columns.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 0.42;
        c.weighty = 0;
        c.insets = new Insets(0, 0, 14, 14);
        columns.add(playCard(), c);
        c.gridy = 1;
        c.weighty = 1;
        c.insets = new Insets(0, 0, 0, 14);
        columns.add(stepsCard(), c);
        c.gridx = 1;
        c.gridy = 0;
        c.weightx = 0.58;
        c.weighty = 0;
        c.insets = new Insets(0, 0, 14, 0);
        columns.add(statusCard(), c);
        c.gridy = 1;
        c.weighty = 1;
        c.insets = new Insets(0, 0, 0, 0);
        columns.add(logCard(), c);
        root.add(columns, BorderLayout.CENTER);

        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(980, 740));
        frame.setSize(1060, 770);
        frame.setLocationRelativeTo(null);
    }

    private JComponent header() {
        JPanel h = new JPanel(new BorderLayout(16, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(Theme.HAIRLINE);
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                g2.setColor(Theme.GOLD);
                g2.fillRect(0, getHeight() - 2, 120, 2);
                g2.dispose();
            }
        };
        h.setOpaque(false);
        h.setBorder(BorderFactory.createEmptyBorder(14, 0, 14, 0));
        JComponent eye = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                g.drawImage(EyePainter.icon(56), 0, 0, null);
            }
        };
        eye.setPreferredSize(new Dimension(56, 56));
        h.add(eye, BorderLayout.WEST);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("JUDICA: TRIAL OF GODS");
        title.setFont(Theme.caps(24f, 0.08f));
        title.setForeground(Theme.SILVER);
        JLabel sub = new JLabel("LAUNCHER");
        sub.setFont(Theme.caps(11f, 0.3f));
        sub.setForeground(Theme.GOLD);
        titles.add(Box.createVerticalStrut(4));
        titles.add(title);
        titles.add(Box.createVerticalStrut(4));
        titles.add(sub);
        h.add(titles, BorderLayout.CENTER);
        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        JLabel caption = new JLabel("SPIELVERSION");
        caption.setFont(Theme.caps(9.5f, 0.2f));
        caption.setForeground(Theme.MUTED);
        version.setFont(Theme.bold(26f));
        version.setForeground(Theme.GOLD_BRIGHT);
        versionDetail.setFont(Theme.font(11.5f));
        versionDetail.setForeground(Theme.MUTED);
        for (JComponent l : new JComponent[]{caption, version, versionDetail}) {
            l.setAlignmentX(Component.RIGHT_ALIGNMENT);
            right.add(l);
        }
        h.add(right, BorderLayout.EAST);
        return h;
    }

    private JComponent playCard() {
        Card card = new Card("SPIELEN");
        JPanel body = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.anchor = GridBagConstraints.WEST;
        serverName.setFont(Theme.strong(17f));
        serverName.setForeground(Theme.SILVER);
        serverAddress.setFont(Theme.font(12.5f));
        serverAddress.setForeground(Theme.MUTED);
        c.insets = new Insets(6, 0, 0, 0);
        body.add(serverName, c);
        c.insets = new Insets(2, 0, 14, 0);
        body.add(serverAddress, c);
        JLabel ramCaption = new JLabel("ARBEITSSPEICHER FÜR MINECRAFT");
        ramCaption.setFont(Theme.caps(10f, 0.14f));
        ramCaption.setForeground(Theme.MUTED);
        c.insets = new Insets(0, 0, 6, 0);
        body.add(ramCaption, c);
        c.insets = new Insets(0, 0, 16, 0);
        body.add(ram, c);
        play.setPreferredSize(new Dimension(200, 52));
        play.addActionListener(e -> play());
        c.insets = new Insets(0, 0, 12, 0);
        body.add(play, c);
        c.insets = new Insets(0, 0, 8, 0);
        body.add(progress, c);
        stepText.setFont(Theme.font(12.5f));
        stepText.setForeground(Theme.TEXT);
        stepText.setVerticalAlignment(JLabel.TOP);
        stepText.setPreferredSize(new Dimension(300, 52));
        c.insets = new Insets(0, 0, 0, 0);
        body.add(stepText, c);
        card.setBody(body);
        return card;
    }

    private JComponent stepsCard() {
        Card card = new Card("SO GEHT'S");
        JPanel body = new JPanel(new BorderLayout(0, 12));
        JLabel text = new JLabel("<html><div style='width:420px'>"
                + "<p style='margin:0 0 7px 0'><b style='color:#E6CB92'>1.</b> Minecraft: Java Edition besitzen, den offiziellen "
                + "<b>Minecraft Launcher</b> einmal starten und anmelden.</p>"
                + "<p style='margin:0 0 7px 0'><b style='color:#E6CB92'>2.</b> <b>Tailscale</b> installieren und mit der Einladung "
                + "anmelden. Der Server ist privat und nur so erreichbar.</p>"
                + "<p style='margin:0'><b style='color:#E6CB92'>3.</b> Hier <b>SPIELEN</b> drücken. Im Minecraft Launcher "
                + "„Judica: Trial of Gods“ wählen, <b>Spielen</b>, im Judica-Menü <b>SPIELEN</b>: du landest direkt auf dem Server.</p></div></html>");
        text.setFont(Theme.font(12.5f));
        text.setForeground(Theme.TEXT);
        text.setVerticalAlignment(JLabel.TOP);
        body.add(text, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.setOpaque(false);
        CutButton tailscale = new CutButton("Tailscale laden", CutButton.Kind.SECONDARY);
        tailscale.addActionListener(e -> browse(Env.TAILSCALE_DOWNLOAD));
        CutButton folder = new CutButton("Spielordner öffnen", CutButton.Kind.SECONDARY);
        folder.addActionListener(e -> openFolder(env.gameDir()));
        buttons.add(tailscale);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(folder);
        body.add(buttons, BorderLayout.SOUTH);
        card.setBody(body);
        return card;
    }

    private JComponent statusCard() {
        Card card = new Card("STATUS");
        CutButton refresh = new CutButton("Aktualisieren", CutButton.Kind.SECONDARY);
        refresh.setPreferredSize(new Dimension(118, 28));
        refresh.addActionListener(e -> refreshStatus(true));
        card.setAccessory(refresh);
        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        for (StatusRow r : new StatusRow[]{rowServer, rowTailscale, rowMinecraft, rowFiles, rowLauncher}) {
            r.setAlignmentX(Component.LEFT_ALIGNMENT);
            r.set(Theme.HIGHLIGHT, "Wird geprüft …", " ", null);
            body.add(r);
        }
        card.setBody(body);
        rowLauncher.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                Manifest m = manifest;
                if (m != null && Manifest.compareVersions(m.launcherVersion(), Env.VERSION) > 0) browse(m.launcherDownload());
            }
        });
        return card;
    }

    private JComponent logCard() {
        Card card = new Card("PROTOKOLL");
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(Theme.mono(12f));
        log.setBackground(Theme.CONSOLE);
        log.setForeground(Theme.TEXT);
        log.setCaretColor(Theme.GOLD);
        log.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JScrollPane scroll = DarkScrollBarUI.style(new JScrollPane(log));
        scroll.getViewport().setOpaque(true);
        scroll.getViewport().setBackground(Theme.CONSOLE);
        scroll.setPreferredSize(new Dimension(300, 120));
        JPanel body = new JPanel(new BorderLayout());
        body.add(scroll, BorderLayout.CENTER);
        card.setBody(body);
        return card;
    }

    // --- behaviour ---------------------------------------------------------------------------------------------------------

    public void start() {
        append("Judica Launcher " + Env.VERSION + " gestartet.");
        refreshStatus(true);
        new Timer(15_000, e -> refreshStatus(false)).start();
    }

    /** Checks everything in the background; {@code reloadManifest} also asks GitHub for the current game data. */
    public void refreshStatus(boolean reloadManifest) {
        if (!checking.compareAndSet(false, true)) return;
        checker.submit(() -> {
            try {
                if (reloadManifest || manifest == null) {
                    try {
                        manifest = Installer.loadManifest(env, http, progressSink());
                        Manifest m = manifest;
                        SwingUtilities.invokeLater(() -> showManifest(m));
                        selfUpdate(m);
                    } catch (IOException e) {
                        String msg = e.getMessage();
                        SwingUtilities.invokeLater(() -> {
                            rowFiles.set(Theme.RED, "Spieldaten-Liste nicht erreichbar", msg, msg);
                            append(msg);
                        });
                    }
                }
                checkServer();
                checkTailscale();
                checkMinecraft();
                checkFiles();
            } finally {
                checking.set(false);
            }
        });
    }

    private void showManifest(Manifest m) {
        version.setText(m.gameVersion());
        versionDetail.setText("Minecraft " + m.minecraft() + " · Fabric " + m.fabricLoader() + " · Launcher " + Env.VERSION);
        serverName.setText(m.serverName());
        serverAddress.setText("Server " + m.serverAddress());
        if (Manifest.compareVersions(m.launcherVersion(), Env.VERSION) > 0) {
            rowLauncher.set(Theme.GOLD, "Neue Version " + m.launcherVersion() + " verfügbar", "Hier klicken zum Herunterladen", m.launcherDownload());
            rowLauncher.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        } else {
            rowLauncher.set(Theme.GREEN, "Version " + Env.VERSION + " ist aktuell", "Spieldaten kommen automatisch von GitHub", null);
        }
    }

    /**
     * The launcher's own update (from 1.2.0 on, {@link Updater}): only for an installed launcher, only while nothing is being installed,
     * one attempt per version. Runs on the status thread; on success the launcher closes and the update script starts the new version.
     */
    private void selfUpdate(Manifest m) {
        Updater updater = new Updater(env, http);
        java.nio.file.Path exe = Updater.appExe();
        if (busy || !updater.shouldUpdate(m, exe)) return;
        busy = true; // at once, so that SPIELEN cannot start an installation in between
        SwingUtilities.invokeLater(() -> {
            play.setEnabled(false);
            ram.setEnabled(false);
            rowLauncher.set(Theme.GOLD, "Update auf " + m.launcherVersion() + " wird geladen …", "Der Launcher startet danach neu", null);
            append("Neue Launcher-Version " + m.launcherVersion() + ": wird geladen und installiert.");
        });
        try {
            java.nio.file.Path msi = updater.download(m);
            updater.apply(m.launcherVersion(), msi, exe);
            SwingUtilities.invokeLater(() -> {
                append("Update geladen und geprüft. Der Launcher schließt sich, installiert " + m.launcherVersion() + " und startet neu.");
                rowLauncher.set(Theme.GOLD, "Update auf " + m.launcherVersion() + " wird installiert", "Der Launcher startet gleich neu", null);
                Timer t = new Timer(1500, e -> System.exit(0));
                t.setRepeats(false);
                t.start();
            });
        } catch (IOException | RuntimeException e) {
            String msg = e.getMessage();
            SwingUtilities.invokeLater(() -> {
                append("Update nicht möglich (" + msg + "). Du kannst den Launcher von GitHub laden.");
                busy = false;
                play.setEnabled(true);
                ram.setEnabled(true);
                showManifest(m);
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void checkServer() {
        Manifest m = manifest;
        if (m == null) return;
        try {
            ServerPing.Result r = ServerPing.ping(m.serverHost(), m.serverPort(), 3000);
            SwingUtilities.invokeLater(() -> rowServer.set(Theme.GREEN, "Online · " + r.online() + " / " + r.max() + " Spieler",
                    "Minecraft " + r.version() + " · Antwort in " + r.millis() + " ms", null));
        } catch (IOException | RuntimeException e) {
            SwingUtilities.invokeLater(() -> rowServer.set(Theme.RED, "Nicht erreichbar",
                    "Tailscale an? Sonst ist der Server gerade aus.", e.getMessage()));
        }
    }

    private void checkTailscale() {
        Env.TailscaleState s = Env.tailscale();
        SwingUtilities.invokeLater(() -> {
            switch (s) {
                case RUNNING -> rowTailscale.set(Theme.GREEN, "Verbunden", "Das private Netz zum Server steht", null);
                case STOPPED -> rowTailscale.set(Theme.GOLD, "Installiert, aber nicht verbunden",
                        "Tailscale öffnen (Symbol unten rechts) und anmelden", null);
                case MISSING -> rowTailscale.set(Theme.RED, "Nicht installiert", "Knopf „Tailscale laden“ links unten", null);
                default -> rowTailscale.set(Theme.HIGHLIGHT, "Unbekannt", "Tailscale antwortet nicht", null);
            }
        });
    }

    private void checkMinecraft() {
        Env.LauncherKind kind = env.minecraftLauncher();
        boolean profiles = Files.isRegularFile(env.minecraftDir.resolve("launcher_profiles.json"))
                || Files.isRegularFile(env.minecraftDir.resolve("launcher_profiles_microsoft_store.json"));
        SwingUtilities.invokeLater(() -> {
            if (kind == Env.LauncherKind.NONE) {
                rowMinecraft.set(Theme.RED, "Nicht gefunden", "Offiziellen Minecraft Launcher von minecraft.net installieren", null);
            } else if (!profiles) {
                rowMinecraft.set(Theme.GOLD, "Installiert, noch nie gestartet", "Einmal öffnen und anmelden", null);
            } else {
                rowMinecraft.set(Theme.GREEN, kind == Env.LauncherKind.STORE ? "Installiert (Microsoft Store / Xbox)" : "Installiert",
                        "Anmeldung mit deinem eigenen Microsoft-Konto", null);
            }
        });
    }

    private void checkFiles() {
        Manifest m = manifest;
        if (m == null) return;
        Path mods = env.gameDir().resolve("mods");
        int missing = 0;
        for (Manifest.Mod mod : m.mods()) {
            Path f = mods.resolve(mod.file());
            try {
                if (!Files.isRegularFile(f) || !dev.judica.launcher.Http.sha1(f).equalsIgnoreCase(mod.sha1())) missing++;
            } catch (IOException e) {
                missing++;
            }
        }
        boolean fabric = Files.isRegularFile(env.minecraftDir.resolve("versions").resolve(m.fabricVersionId()).resolve(m.fabricVersionId() + ".json"));
        int count = missing;
        SwingUtilities.invokeLater(() -> {
            if (count == 0 && fabric) {
                rowFiles.set(Theme.GREEN, "Judica " + m.gameVersion() + " ist installiert", "Fabric " + m.fabricLoader() + " · " + m.mods().size() + " Mods geprüft", null);
            } else if (count == m.mods().size()) {
                rowFiles.set(Theme.GOLD, "Noch nicht installiert", "SPIELEN lädt alles herunter", null);
            } else {
                rowFiles.set(Theme.GOLD, "Update auf " + m.gameVersion() + " verfügbar", "SPIELEN lädt die neuen Dateien", null);
            }
        });
    }

    private Installer.Progress progressSink() {
        return new Installer.Progress() {
            @Override
            public void step(String text, double fraction) {
                SwingUtilities.invokeLater(() -> {
                    stepText.setText("<html>" + escape(text) + "</html>");
                    progress.setValue(fraction);
                });
            }

            @Override
            public void log(String line) {
                append(line);
            }
        };
    }

    private void play() {
        if (busy) return;
        busy = true;
        play.setEnabled(false);
        ram.setEnabled(false);
        int ramGb = ram.value();
        worker.submit(() -> {
            Installer.Progress p = progressSink();
            try {
                p.step("Spieldaten-Liste von GitHub laden", 0.02);
                Manifest m = Installer.loadManifest(env, http, p);
                manifest = m;
                SwingUtilities.invokeLater(() -> showManifest(m));
                if (env.minecraftLauncher() == Env.LauncherKind.NONE) {
                    throw new IOException("Der offizielle Minecraft Launcher ist nicht installiert. Lade ihn von minecraft.net herunter, "
                            + "starte ihn einmal und melde dich an.");
                }
                while (Env.minecraftLauncherRunning()) {
                    if (!askToCloseLauncher()) {
                        p.step("Abgebrochen", -1);
                        return;
                    }
                }
                new Installer(env, http).install(m, ramGb, iconDataUri(), p);
                p.step("Minecraft Launcher wird geöffnet …", 1.0);
                env.startMinecraftLauncher();
                append("Minecraft Launcher geöffnet.");
                p.step("Im Minecraft Launcher „Judica: Trial of Gods“ wählen und SPIELEN drücken. "
                        + "Im Judica-Menü bringt dich SPIELEN direkt auf „" + m.serverName() + "“.", 1.0);
                if (Env.tailscale() != Env.TailscaleState.RUNNING) {
                    append("Hinweis: Tailscale ist nicht verbunden. Ohne Tailscale ist der Server nicht erreichbar.");
                }
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                append("Fehler: " + msg);
                p.step("Fehler: " + msg, -1);
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, msg, "Judica Launcher", JOptionPane.ERROR_MESSAGE));
            } finally {
                busy = false;
                SwingUtilities.invokeLater(() -> {
                    play.setEnabled(true);
                    ram.setEnabled(true);
                });
                refreshStatus(false);
            }
        });
    }

    /** Blocks the worker until the player answers. */
    private boolean askToCloseLauncher() throws Exception {
        final int[] answer = new int[1];
        SwingUtilities.invokeAndWait(() -> answer[0] = JOptionPane.showOptionDialog(frame,
                "Der Minecraft Launcher ist gerade geöffnet.\nBitte schließe ihn, damit das Judica-Profil übernommen wird.",
                "Judica Launcher", JOptionPane.OK_CANCEL_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                new Object[]{"Ist geschlossen, weiter", "Abbrechen"}, "Ist geschlossen, weiter"));
        if (answer[0] != 0) return false;
        Thread.sleep(1500);
        return true;
    }

    static String iconDataUri() {
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(EyePainter.icon(128), "png", png);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
        } catch (IOException e) {
            return "Furnace";
        }
    }

    private void append(String line) {
        String stamped = LocalTime.now().format(CLOCK) + "  " + line;
        try {
            Files.createDirectories(env.launcherDir());
            Files.writeString(env.launcherDir().resolve("launcher.log"), stamped + System.lineSeparator(),
                    java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // the window still shows it
        }
        SwingUtilities.invokeLater(() -> {
            log.append(stamped + "\n");
            log.setCaretPosition(log.getDocument().getLength());
        });
    }

    private void browse(String url) {
        try {
            Desktop.getDesktop().browse(URI.create(url));
        } catch (Exception e) {
            append("Browser ließ sich nicht öffnen: " + url);
        }
    }

    private void openFolder(Path dir) {
        try {
            Files.createDirectories(dir);
            Desktop.getDesktop().open(dir.toFile());
        } catch (Exception e) {
            append("Ordner ließ sich nicht öffnen: " + dir);
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
