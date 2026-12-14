package dev.judica.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Prepares everything the official Minecraft Launcher needs to start Judica: the Fabric version, our own game folder with the
 * mods (each checked by SHA-1), the server in the server list, and a profile "Judica: Trial of Gods". Sign-in and the game start
 * stay with the official launcher, so every player plays with their own Microsoft account.
 */
public final class Installer {
    public static final String PROFILE_KEY = "judica";
    public static final String PROFILE_NAME = "Judica: Trial of Gods";
    static final List<String> PROFILE_FILES = List.of("launcher_profiles.json", "launcher_profiles_microsoft_store.json");

    public interface Progress {
        void step(String text, double fraction);

        void log(String line);
    }

    private final Env env;
    private final Http http;

    public Installer(Env env, Http http) {
        this.env = env;
        this.http = http;
    }

    /** Loads the manifest from GitHub and keeps a copy; without network the last copy is used. */
    public static Manifest loadManifest(Env env, Http http, Progress p) throws IOException {
        Path cache = env.launcherDir().resolve("manifest.json");
        if (env.manifestFile != null) return Manifest.parse(Files.readString(env.manifestFile, StandardCharsets.UTF_8));
        try {
            String text = http.text(Env.MANIFEST_URL);
            Manifest m = Manifest.parse(text);
            Env.writeAtomic(cache, text);
            return m;
        } catch (IOException | RuntimeException e) {
            if (Files.isRegularFile(cache)) {
                p.log("Manifest nicht erreichbar (" + e.getMessage() + "), nutze die letzte gespeicherte Fassung.");
                return Manifest.parse(Files.readString(cache, StandardCharsets.UTF_8));
            }
            throw new IOException("Die Spieldaten-Liste konnte nicht geladen werden. Bist du mit dem Internet verbunden? (" + e.getMessage() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Abgebrochen", e);
        }
    }

    public void install(Manifest m, int ramGb, String iconDataUri, Progress p) throws IOException, InterruptedException {
        if (profileFiles().isEmpty()) {
            throw new IOException("Der Minecraft Launcher wurde auf diesem PC noch nie gestartet. Öffne ihn einmal, melde dich an "
                    + "und drücke dann hier noch einmal SPIELEN.");
        }
        p.step("Fabric " + m.fabricLoader() + " für Minecraft " + m.minecraft() + " einrichten", 0.05);
        installFabric(m, p);
        syncMods(m, p);
        p.step("Server in die Serverliste eintragen", 0.92);
        ensureServerList(m, p);
        p.step("Profil im Minecraft Launcher eintragen", 0.96);
        writeProfile(m, ramGb, iconDataUri, p);
        p.step("Fertig", 1.0);
    }

    // --- Fabric ------------------------------------------------------------------------------------------------------------

    void installFabric(Manifest m, Progress p) throws IOException, InterruptedException {
        String id = m.fabricVersionId();
        Path dir = env.minecraftDir.resolve("versions").resolve(id);
        Path json = dir.resolve(id + ".json");
        if (Files.isRegularFile(json)) {
            try {
                if (id.equals(Json.object(Files.readString(json, StandardCharsets.UTF_8)).get("id"))) {
                    p.log("Fabric-Version " + id + " ist schon eingerichtet.");
                    ensureDummyJar(dir, id);
                    return;
                }
            } catch (RuntimeException e) {
                p.log("Fabric-Version " + id + " ist beschädigt, wird neu geladen.");
            }
        }
        String url = "https://meta.fabricmc.net/v2/versions/loader/" + m.minecraft() + "/" + m.fabricLoader() + "/profile/json";
        String text = http.text(url);
        Map<String, Object> profile = Json.object(text);
        if (!id.equals(profile.get("id")) || !m.minecraft().equals(profile.get("inheritsFrom"))) {
            throw new IOException("Fabric lieferte ein unerwartetes Profil: " + profile.get("id"));
        }
        Env.writeAtomic(json, text);
        ensureDummyJar(dir, id);
        p.log("Fabric-Version " + id + " eingerichtet.");
    }

    /** The official launcher expects a jar next to every version file; Fabric's installer leaves an empty one too. */
    private static void ensureDummyJar(Path dir, String id) throws IOException {
        Path jar = dir.resolve(id + ".jar");
        if (!Files.exists(jar)) Files.createFile(jar);
    }

    // --- mods --------------------------------------------------------------------------------------------------------------

    void syncMods(Manifest m, Progress p) throws IOException, InterruptedException {
        Path mods = env.gameDir().resolve("mods");
        Files.createDirectories(mods);
        Set<String> wanted = new HashSet<>();
        int n = m.mods().size();
        for (int k = 0; k < n; k++) {
            Manifest.Mod mod = m.mods().get(k);
            wanted.add(mod.file().toLowerCase(Locale.ROOT));
            Path target = mods.resolve(mod.file());
            double from = 0.10 + 0.80 * k / n;
            double span = 0.80 / n;
            if (Files.isRegularFile(target) && Http.sha1(target).equalsIgnoreCase(mod.sha1())) {
                p.step(mod.file() + " ist aktuell", from + span);
                continue;
            }
            p.step("Lade " + mod.file(), from);
            http.download(mod.url(), target, mod.sha1(), bytes -> p.step("Lade " + mod.file() + " (" + (bytes / 1024) + " KB)", from + span * 0.9));
            p.log("Geladen und geprüft: " + mod.file());
        }
        // The folder belongs to the launcher: anything else (an old Judica version, for instance) would break the game.
        try (DirectoryStream<Path> files = Files.newDirectoryStream(mods, "*.{jar,part}")) {
            for (Path f : files) {
                if (!wanted.contains(f.getFileName().toString().toLowerCase(Locale.ROOT))) {
                    Path old = env.gameDir().resolve("mods-alt").resolve(f.getFileName());
                    Files.createDirectories(old.getParent());
                    Files.move(f, old, StandardCopyOption.REPLACE_EXISTING);
                    p.log("Nicht mehr benötigt, verschoben nach mods-alt: " + f.getFileName());
                }
            }
        }
    }

    // --- server list -------------------------------------------------------------------------------------------------------

    void ensureServerList(Manifest m, Progress p) throws IOException {
        Path servers = env.gameDir().resolve("servers.dat");
        byte[] old = Files.isRegularFile(servers) ? Files.readAllBytes(servers) : null;
        byte[] updated;
        try {
            updated = Nbt.ensureServer(old, m.serverName(), m.serverAddress());
        } catch (IOException e) {
            p.log("servers.dat war beschädigt, wird neu angelegt.");
            Files.copy(servers, servers.resolveSibling("servers.dat.beschaedigt"), StandardCopyOption.REPLACE_EXISTING);
            updated = Nbt.ensureServer(null, m.serverName(), m.serverAddress());
        }
        Env.writeAtomic(servers, updated);
        writeServerConfig(m);
    }

    /**
     * {@code config/judica-server.properties} in the game folder: with it, SPIELEN in Judica's main menu joins this server directly instead of
     * opening the list of worlds, and MATCH BEITRETEN is switched off (Judica mod 0.27.0 and later; older versions ignore the file).
     */
    void writeServerConfig(Manifest m) throws IOException {
        String text = "# Geschrieben vom Judica Launcher " + Env.VERSION + ". SPIELEN im Hauptmenü verbindet direkt mit diesem Server.\n"
                + "name=" + escape(m.serverName()) + "\n"
                + "address=" + escape(m.serverAddress()) + "\n";
        Path file = env.gameDir().resolve("config").resolve("judica-server.properties");
        Files.createDirectories(file.getParent());
        Env.writeAtomic(file, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** A value for a properties file: backslashes, line breaks and non-ASCII escaped, so the file is read back as written. */
    static String escape(String value) {
        StringBuilder b = new StringBuilder();
        for (char c : value.toCharArray()) {
            if (c == '\\') b.append("\\\\");
            else if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if (c < 0x20 || c > 0x7e) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.toString();
    }

    // --- launcher profile --------------------------------------------------------------------------------------------------

    List<Path> profileFiles() {
        return PROFILE_FILES.stream().map(env.minecraftDir::resolve).filter(Files::isRegularFile).toList();
    }

    static String javaArgs(int ramGb) {
        return "-Xmx" + ramGb + "G -XX:+UnlockExperimentalVMOptions -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 "
                + "-XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M";
    }

    void writeProfile(Manifest m, int ramGb, String iconDataUri, Progress p) throws IOException {
        String now = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString();
        for (Path file : profileFiles()) {
            Path backup = file.resolveSibling(file.getFileName() + ".vor-judica");
            if (!Files.exists(backup)) Files.copy(file, backup);
            Map<String, Object> root = Json.object(Files.readString(file, StandardCharsets.UTF_8));
            Object profilesValue = root.get("profiles");
            @SuppressWarnings("unchecked")
            Map<String, Object> profiles = profilesValue instanceof Map ? (Map<String, Object>) profilesValue : new LinkedHashMap<>();
            Object existing = profiles.get(PROFILE_KEY);
            @SuppressWarnings("unchecked")
            Map<String, Object> profile = existing instanceof Map ? (Map<String, Object>) existing : new LinkedHashMap<>();
            profile.putIfAbsent("created", now);
            profile.put("icon", iconDataUri);
            profile.put("lastUsed", now);
            profile.put("lastVersionId", m.fabricVersionId());
            profile.put("name", PROFILE_NAME);
            profile.put("type", "custom");
            profile.put("gameDir", env.gameDir().toAbsolutePath().toString());
            profile.put("javaArgs", javaArgs(ramGb));
            profiles.put(PROFILE_KEY, profile);
            root.put("profiles", profiles);
            Env.writeAtomic(file, Json.write(root));
            p.log("Profil \"" + PROFILE_NAME + "\" in " + file.getFileName() + " eingetragen (" + ramGb + " GB Arbeitsspeicher).");
        }
    }
}
