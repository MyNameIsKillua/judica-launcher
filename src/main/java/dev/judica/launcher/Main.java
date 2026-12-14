package dev.judica.launcher;

import dev.judica.launcher.ui.LauncherWindow;
import dev.judica.launcher.ui.Theme;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/**
 * Starts the window. For checks without clicking:
 * <ul>
 *     <li>{@code --install-only}: installs like SPIELEN, prints the log, does not open the Minecraft Launcher;</li>
 *     <li>{@code --screenshot <file.png>}: draws the window into a picture after the status checks;</li>
 *     <li>{@code --minecraft-dir}, {@code --base-dir}, {@code --manifest-file}: other folders / a local manifest (tests).</li>
 * </ul>
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Env defaults = Env.system();
        Path mc = defaults.minecraftDir;
        Path base = defaults.base;
        Path manifestFile = null;
        Path screenshot = null;
        boolean installOnly = false;
        int ram = 4;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--minecraft-dir" -> mc = Path.of(args[++i]);
                case "--base-dir" -> base = Path.of(args[++i]);
                case "--manifest-file" -> manifestFile = Path.of(args[++i]);
                case "--screenshot" -> screenshot = Path.of(args[++i]);
                case "--ram" -> ram = Integer.parseInt(args[++i]);
                case "--install-only" -> installOnly = true;
                default -> throw new IllegalArgumentException("Unbekannte Option: " + args[i]);
            }
        }
        Env env = new Env(mc, base);
        env.manifestFile = manifestFile;
        if (installOnly) {
            installOnly(env, ram);
            return;
        }
        Theme.install();
        if (screenshot != null) {
            screenshot(env, screenshot);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            LauncherWindow w = new LauncherWindow(env);
            w.frame().setVisible(true);
            w.start();
        });
    }

    private static void installOnly(Env env, int ram) throws Exception {
        Installer.Progress p = new Installer.Progress() {
            @Override
            public void step(String text, double fraction) {
                System.out.printf("[%3.0f%%] %s%n", Math.max(0, fraction) * 100, text);
            }

            @Override
            public void log(String line) {
                System.out.println("       " + line);
            }
        };
        Http http = new Http(Env.VERSION);
        Manifest m = Installer.loadManifest(env, http, p);
        new Installer(env, http).install(m, ram, "Furnace", p);
    }

    private static void screenshot(Env env, Path out) throws Exception {
        LauncherWindow[] holder = new LauncherWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            holder[0] = new LauncherWindow(env);
            JFrame f = holder[0].frame();
            f.addNotify();
            f.validate();
            holder[0].start();
        });
        Thread.sleep(9000);
        SwingUtilities.invokeAndWait(() -> {
            JFrame f = holder[0].frame();
            f.validate();
            BufferedImage img = new BufferedImage(f.getContentPane().getWidth(), f.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            f.getContentPane().printAll(g);
            g.dispose();
            try {
                ImageIO.write(img, "png", out.toFile());
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            f.dispose();
        });
        System.exit(0);
    }
}
