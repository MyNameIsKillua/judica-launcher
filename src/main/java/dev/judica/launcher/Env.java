package dev.judica.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/** Where things live on the player's PC, the launcher's own settings, and the helpers that look at the rest of the system. */
public final class Env {
    public static final String VERSION = "1.1.0";
    public static final String REPO = "MyNameIsKillua/judica-launcher";
    public static final String MANIFEST_URL = "https://raw.githubusercontent.com/" + REPO + "/main/manifest.json";
    public static final String RELEASES_URL = "https://github.com/" + REPO + "/releases";
    public static final String TAILSCALE_DOWNLOAD = "https://tailscale.com/download/windows";
    public static final String MINECRAFT_DOWNLOAD = "https://www.minecraft.net/download";
    public static final String STORE_FAMILY = "Microsoft.4297127D64EC6_8wekyb3d8bbwe";

    /** {@code .minecraft} of the official launcher. */
    public final Path minecraftDir;
    /** Our own folder: {@code %APPDATA%\.judica}. */
    public final Path base;
    /** For tests: read the manifest from this file instead of GitHub. */
    public Path manifestFile;

    public Env(Path minecraftDir, Path base) {
        this.minecraftDir = minecraftDir;
        this.base = base;
    }

    public static Env system() {
        String appData = System.getenv("APPDATA");
        Path roaming = appData != null ? Path.of(appData) : Path.of(System.getProperty("user.home"), "AppData", "Roaming");
        return new Env(roaming.resolve(".minecraft"), roaming.resolve(".judica"));
    }

    /** The game folder of the Judica profile: mods, worlds, options and logs stay apart from every other installation. */
    public Path gameDir() {
        return base.resolve("game");
    }

    public Path launcherDir() {
        return base.resolve("launcher");
    }

    // --- settings ----------------------------------------------------------------------------------------------------------

    public Properties loadSettings() {
        Properties p = new Properties();
        Path f = launcherDir().resolve("settings.properties");
        if (Files.isRegularFile(f)) {
            try (InputStream in = Files.newInputStream(f)) {
                p.load(in);
            } catch (IOException ignored) {
                // defaults
            }
        }
        return p;
    }

    public void saveSettings(Properties p) throws IOException {
        Files.createDirectories(launcherDir());
        Path f = launcherDir().resolve("settings.properties");
        Path tmp = f.resolveSibling("settings.properties.next");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            p.store(out, "Judica Launcher");
        }
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }

    public static void writeAtomic(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".judica-next");
        Files.write(tmp, data);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public static void writeAtomic(Path target, String text) throws IOException {
        writeAtomic(target, text.getBytes(StandardCharsets.UTF_8));
    }

    // --- the official Minecraft Launcher ---------------------------------------------------------------------------------

    public enum LauncherKind {STORE, CLASSIC, NONE}

    public LauncherKind minecraftLauncher() {
        String local = System.getenv("LOCALAPPDATA");
        if (local != null && Files.isDirectory(Path.of(local, "Packages", STORE_FAMILY))) return LauncherKind.STORE;
        if (Files.isRegularFile(classicLauncherExe())) return LauncherKind.CLASSIC;
        if (Files.isDirectory(Path.of("C:\\XboxGames\\Minecraft Launcher"))) return LauncherKind.STORE;
        return LauncherKind.NONE;
    }

    private static Path classicLauncherExe() {
        String pf86 = System.getenv("ProgramFiles(x86)");
        return Path.of(pf86 != null ? pf86 : "C:\\Program Files (x86)", "Minecraft Launcher", "MinecraftLauncher.exe");
    }

    /** True while the official launcher runs: it would overwrite our profile when it saves its own. */
    public static boolean minecraftLauncherRunning() {
        return ProcessHandle.allProcesses().anyMatch(ph -> ph.info().command().map(c -> {
            String l = c.toLowerCase(Locale.ROOT);
            return l.endsWith("minecraftlauncher.exe") || (l.contains("\\minecraft launcher\\") && l.endsWith("minecraft.exe"));
        }).orElse(false));
    }

    public void startMinecraftLauncher() throws IOException {
        switch (minecraftLauncher()) {
            case STORE -> new ProcessBuilder("explorer.exe", "shell:AppsFolder\\" + STORE_FAMILY + "!Minecraft").start();
            case CLASSIC -> new ProcessBuilder(classicLauncherExe().toString()).start();
            case NONE -> throw new IOException("Der offizielle Minecraft Launcher ist nicht installiert.");
        }
    }

    // --- Tailscale ---------------------------------------------------------------------------------------------------------

    public enum TailscaleState {MISSING, STOPPED, RUNNING, UNKNOWN}

    public static TailscaleState tailscale() {
        String pf = System.getenv("ProgramFiles");
        Path exe = Path.of(pf != null ? pf : "C:\\Program Files", "Tailscale", "tailscale.exe");
        if (!Files.isRegularFile(exe)) return TailscaleState.MISSING;
        try {
            Process p = new ProcessBuilder(List.of(exe.toString(), "status", "--json")).redirectErrorStream(true).start();
            byte[] out = p.getInputStream().readAllBytes();
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return TailscaleState.UNKNOWN;
            }
            String text = new String(out, StandardCharsets.UTF_8);
            int brace = text.indexOf('{');
            if (brace < 0) return TailscaleState.STOPPED;
            Object state = Json.object(text.substring(brace)).get("BackendState");
            return "Running".equals(state) ? TailscaleState.RUNNING : TailscaleState.STOPPED;
        } catch (IOException | RuntimeException e) {
            return TailscaleState.UNKNOWN;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return TailscaleState.UNKNOWN;
        }
    }
}
