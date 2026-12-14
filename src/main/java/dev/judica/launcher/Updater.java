package dev.judica.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The launcher updates itself (from 1.2.0 on): if the manifest names a newer launcher with its MSI package, an installed launcher
 * downloads the package (SHA-1 checked, like the mods), closes, lets a small script install it silently once it has closed (per-user,
 * no administrator rights, the same upgrade code as the setup EXE) and starts the new version. A portable copy (from the ZIP) does not
 * update itself: it only points to the download page, as before.
 *
 * <p>One attempt per version: if the installer fails, the launcher does not try again in a loop on every start; it shows the download
 * link instead.
 */
public final class Updater {
    public static final String TRIED_KEY = "updateTried";

    private final Env env;
    private final Http http;

    public Updater(Env env, Http http) {
        this.env = env;
        this.http = http;
    }

    /** The EXE of the running launcher, as its jpackage start program reports it; null when started otherwise (tests, IDE). */
    public static Path appExe() {
        String p = System.getProperty("jpackage.app-path");
        return p == null || p.isBlank() ? null : Path.of(p);
    }

    /**
     * Whether {@code exe} is an installed launcher: the setup installs it per user into {@code %LOCALAPPDATA%\Judica Launcher}. Anything else
     * (the unpacked ZIP, a build folder) is portable and is not touched.
     */
    public static boolean installed(Path exe, Path localAppData) {
        if (exe == null || localAppData == null) return false;
        Path dir = exe.toAbsolutePath().normalize().getParent();
        return dir != null && dir.equals(localAppData.resolve("Judica Launcher").toAbsolutePath().normalize());
    }

    public static Path localAppData() {
        String v = System.getenv("LOCALAPPDATA");
        return v == null || v.isBlank() ? null : Path.of(v);
    }

    /** Whether the manifest offers an update this launcher should install by itself now. */
    public boolean shouldUpdate(Manifest m, Path exe) {
        if (m.launcherPackage() == null || Manifest.compareVersions(m.launcherVersion(), Env.VERSION) <= 0) return false;
        if (!installed(exe, localAppData())) return false;
        return !m.launcherVersion().equals(env.loadSettings().getProperty(TRIED_KEY));
    }

    public Path updateDir() {
        return env.launcherDir().resolve("update");
    }

    /** Downloads the package, or takes the one already there if its SHA-1 is right. @return the MSI file */
    public Path download(Manifest m) throws IOException, InterruptedException {
        Manifest.LauncherPackage pkg = m.launcherPackage();
        Path target = updateDir().resolve(pkg.file());
        if (Files.isRegularFile(target) && Http.sha1(target).equals(pkg.sha1())) return target;
        Files.createDirectories(updateDir());
        http.download(pkg.url(), target, pkg.sha1(), null);
        return target;
    }

    /**
     * Notes the attempt, writes the script and starts it in its own window; the caller must close the launcher right after, so that the
     * installer can replace its files. The script waits for this process to end (at most a minute), installs, writes the installer's exit
     * code next to its log and starts the launcher again.
     */
    public void apply(String version, Path msi, Path exe) throws IOException {
        Properties s = env.loadSettings();
        s.setProperty(TRIED_KEY, version);
        env.saveSettings(s);
        Path script = updateDir().resolve("update-" + version + ".cmd");
        Path log = updateDir().resolve("update-" + version + ".log");
        Path result = updateDir().resolve("update-" + version + ".result");
        Files.writeString(script, script(ProcessHandle.current().pid(), msi, exe, log, result), StandardCharsets.UTF_8);
        new ProcessBuilder("cmd.exe", "/c", "start", "\"Judica Launcher Update\"", "/min", "cmd.exe", "/c", "\"" + script + "\"")
                .directory(updateDir().toFile()).start();
    }

    /** The update script (cmd, UTF-8 after {@code chcp 65001}). */
    static String script(long pid, Path msi, Path exe, Path log, Path result) {
        String nl = "\r\n";
        return "@echo off" + nl
                + "chcp 65001 >nul" + nl
                + "rem Judica Launcher: Update nach dem Schliessen des Launchers installieren und ihn neu starten." + nl
                + "set /a n=0" + nl
                + ":wait" + nl
                + "tasklist /FI \"PID eq " + pid + "\" /NH | find \" " + pid + " \" >nul" + nl
                + "if errorlevel 1 goto install" + nl
                + "set /a n+=1" + nl
                + "if %n% geq 60 goto install" + nl
                + "ping -n 2 127.0.0.1 >nul" + nl
                + "goto wait" + nl
                + ":install" + nl
                + "msiexec /i " + quote(msi) + " /qn /norestart /l*v " + quote(log) + nl
                + ">" + quote(result) + " echo %errorlevel%" + nl
                + "start \"\" " + quote(exe) + nl;
    }

    /** A path in double quotes for cmd; {@code %} doubled so that cmd does not read it as a variable. */
    static String quote(Path p) {
        return "\"" + p.toAbsolutePath().toString().replace("%", "%%") + "\"";
    }
}
