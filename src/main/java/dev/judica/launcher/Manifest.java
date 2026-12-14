package dev.judica.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What the launcher installs, read from {@code manifest.json} in the launcher's GitHub repository. Changing the game version,
 * the server address or a mod needs only a new manifest, not a new EXE.
 */
public record Manifest(int schema, String gameName, String gameVersion, String launcherVersion, String launcherDownload,
                       String minecraft, String fabricLoader, String serverName, String serverAddress, List<Mod> mods, LauncherPackage launcherPackage) {

    public static final int SCHEMA = 1;
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern FILE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\\.jar");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");

    public record Mod(String id, String file, String url, String sha1) {
    }

    /**
     * The MSI package of the launcher version the manifest names ({@code launcher.installer}, optional): with it an installed launcher
     * updates itself (from 1.2.0 on). Launchers before 1.2.0 ignore the field.
     */
    public record LauncherPackage(String file, String url, String sha1) {
    }

    private static final Pattern MSI = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\\.msi");

    public static Manifest parse(String json) {
        Map<String, Object> m = Json.object(json);
        int schema = m.get("schema") instanceof Json.Num n ? n.intValue() : 0;
        if (schema != SCHEMA) throw new IllegalArgumentException("Manifest-Schema " + schema + " wird nicht unterstützt (erwartet " + SCHEMA + ")");
        Map<String, Object> game = Json.obj(m, "game");
        Map<String, Object> launcher = Json.obj(m, "launcher");
        Map<String, Object> server = Json.obj(m, "server");
        List<Mod> mods = new ArrayList<>();
        for (Object o : Json.list(m, "mods")) {
            if (!(o instanceof Map)) throw new IllegalArgumentException("Mod-Eintrag ist kein Objekt");
            @SuppressWarnings("unchecked") Map<String, Object> mod = (Map<String, Object>) o;
            Mod entry = new Mod(Json.str(mod, "id"), Json.str(mod, "file"), Json.str(mod, "url"), Json.str(mod, "sha1").toLowerCase());
            if (!FILE.matcher(entry.file()).matches()) throw new IllegalArgumentException("Ungültiger Dateiname: " + entry.file());
            if (!SHA1.matcher(entry.sha1()).matches()) throw new IllegalArgumentException("Ungültige SHA-1 für " + entry.file());
            if (!entry.url().startsWith("https://")) throw new IllegalArgumentException("Nur HTTPS-Downloads erlaubt: " + entry.url());
            mods.add(entry);
        }
        if (mods.isEmpty()) throw new IllegalArgumentException("Manifest nennt keine Mods");
        LauncherPackage installer = null;
        if (launcher.get("installer") instanceof Map<?, ?>) {
            Map<String, Object> in = Json.obj(launcher, "installer");
            installer = new LauncherPackage(Json.str(in, "file"), Json.str(in, "url"), Json.str(in, "sha1").toLowerCase());
            if (!MSI.matcher(installer.file()).matches()) throw new IllegalArgumentException("Ungültiger Installer-Name: " + installer.file());
            if (!SHA1.matcher(installer.sha1()).matches()) throw new IllegalArgumentException("Ungültige SHA-1 für " + installer.file());
            if (!installer.url().startsWith("https://")) throw new IllegalArgumentException("Nur HTTPS-Downloads erlaubt: " + installer.url());
        }
        Manifest result = new Manifest(schema, Json.str(game, "name"), Json.str(game, "version"), Json.str(launcher, "version"),
                Json.str(launcher, "download"), Json.str(m, "minecraft"), Json.str(m, "fabricLoader"), Json.str(server, "name"),
                Json.str(server, "address"), List.copyOf(mods), installer);
        for (String v : List.of(result.minecraft, result.fabricLoader, result.gameVersion, result.launcherVersion)) {
            if (!VERSION.matcher(v).matches()) throw new IllegalArgumentException("Ungültige Versionsangabe: " + v);
        }
        return result;
    }

    /** The Fabric version id the Minecraft Launcher shows, e.g. {@code fabric-loader-0.20.1-26.3}. */
    public String fabricVersionId() {
        return "fabric-loader-" + fabricLoader + "-" + minecraft;
    }

    public String serverHost() {
        int colon = serverAddress.lastIndexOf(':');
        return colon > 0 && serverAddress.indexOf(':') == colon ? serverAddress.substring(0, colon) : serverAddress;
    }

    public int serverPort() {
        int colon = serverAddress.lastIndexOf(':');
        if (colon > 0 && serverAddress.indexOf(':') == colon) return Integer.parseInt(serverAddress.substring(colon + 1));
        return 25565;
    }

    /** Compares dotted versions numerically ("1.10.0" > "1.9.3"); non-numeric parts compare as text. */
    public static int compareVersions(String a, String b) {
        String[] x = a.split("[.+-]");
        String[] y = b.split("[.+-]");
        for (int k = 0; k < Math.max(x.length, y.length); k++) {
            String p = k < x.length ? x[k] : "0";
            String q = k < y.length ? y[k] : "0";
            int c;
            if (p.matches("\\d+") && q.matches("\\d+")) c = Long.compare(Long.parseLong(p), Long.parseLong(q));
            else c = p.compareTo(q);
            if (c != 0) return c;
        }
        return 0;
    }
}
