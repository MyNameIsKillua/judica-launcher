package dev.judica.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks without network or Minecraft, run by {@code build.ps1} before anything is packaged. A failure stops the build. */
public final class SelfTest {
    private static final List<String> FAILED = new ArrayList<>();
    private static int passed;
    private static Path repoRoot = Path.of(".");

    public static void main(String[] args) throws Exception {
        Path repo = Path.of(args.length > 0 ? args[0] : ".");
        repoRoot = repo;
        jsonRoundTrip();
        jsonKeepsUnknownFieldsAndOrder();
        nbtServerListAddsOnceAndKeepsOthers();
        nbtNewFile();
        manifestOfRepository(repo.resolve("manifest.json"));
        manifestRejectsBadInput();
        versionsCompare();
        selfUpdate();
        varIntRoundTrip();
        profileWrittenNextToOthers();
        System.out.println("SelfTest: " + passed + " bestanden, " + FAILED.size() + " fehlgeschlagen");
        if (!FAILED.isEmpty()) {
            FAILED.forEach(f -> System.out.println("  FEHLER: " + f));
            System.exit(1);
        }
    }

    private static void check(boolean ok, String what) {
        if (ok) passed++;
        else FAILED.add(what);
    }

    private static void jsonRoundTrip() {
        String text = "{\"a\":1,\"b\":[true,false,null,\"x\\\"y\\u00e4\"],\"c\":{\"d\":-2.5e3}}";
        Object v = Json.parse(text);
        Object again = Json.parse(Json.write(v));
        check(Json.write(v).equals(Json.write(again)), "JSON: Schreiben und Lesen ergibt dasselbe");
        check(((Map<?, ?>) v).get("a").equals(new Json.Num("1")), "JSON: Zahl bleibt Text");
        check(Json.write(v).contains("\"x\\\"yä\""), "JSON: Escapes");
    }

    private static void jsonKeepsUnknownFieldsAndOrder() {
        String text = "{\"zeta\":1,\"profiles\":{},\"alpha\":{\"keep\":[1,2]}}";
        Map<String, Object> m = Json.object(text);
        String out = Json.write(m);
        check(out.indexOf("zeta") < out.indexOf("profiles") && out.indexOf("profiles") < out.indexOf("alpha"), "JSON: Reihenfolge bleibt");
        check(out.contains("\"keep\""), "JSON: unbekannte Felder bleiben");
    }

    private static void nbtServerListAddsOnceAndKeepsOthers() throws Exception {
        byte[] first = Nbt.ensureServer(null, "Anderer", "example.org");
        byte[] second = Nbt.ensureServer(first, "Judica", "100.103.5.55");
        byte[] third = Nbt.ensureServer(second, "Judica neu", "100.103.5.55");
        List<String> ips = Nbt.serverAddresses(third);
        check(ips.equals(List.of("100.103.5.55", "example.org")), "NBT: Judica oben, anderer Server bleibt (" + ips + ")");
        check(new String(third, StandardCharsets.ISO_8859_1).contains("Judica neu"), "NBT: Name wird aktualisiert");
        check(Nbt.serverAddresses(Nbt.write(Nbt.read(third))).equals(ips), "NBT: Lesen und Schreiben verlustfrei");
    }

    private static void nbtNewFile() throws Exception {
        byte[] data = Nbt.ensureServer(new byte[0], "Judica", "100.103.5.55");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        check(in.readByte() == Nbt.COMPOUND && in.readUTF().isEmpty(), "NBT: neue Datei beginnt mit leerem Wurzel-Compound");
    }

    private static void manifestOfRepository(Path file) throws Exception {
        Manifest m = Manifest.parse(Files.readString(file, StandardCharsets.UTF_8));
        check(m.fabricVersionId().equals("fabric-loader-" + m.fabricLoader() + "-" + m.minecraft()), "Manifest: Fabric-ID");
        check(m.mods().stream().anyMatch(x -> x.id().equals("judica")), "Manifest: Judica-Mod vorhanden");
        check(m.mods().stream().anyMatch(x -> x.id().equals("fabric-api")), "Manifest: Fabric API vorhanden");
        check(m.mods().stream().anyMatch(x -> x.file().equals("judica-" + m.gameVersion() + ".jar")), "Manifest: Spielversion passt zur Mod-Datei");
        check(Manifest.compareVersions(m.launcherVersion(), Env.VERSION) <= 0, "Manifest: Launcher-Version nicht neuer als dieser Build");
        check(m.serverPort() == 25565, "Manifest: Standard-Port");
    }

    private static void manifestRejectsBadInput() {
        String ok = "{\"schema\":1,\"game\":{\"name\":\"J\",\"version\":\"1.0\"},\"launcher\":{\"version\":\"1.0.0\",\"download\":\"https://x\"},"
                + "\"minecraft\":\"26.3\",\"fabricLoader\":\"0.20.1\",\"server\":{\"name\":\"J\",\"address\":\"h:25570\"},"
                + "\"mods\":[{\"id\":\"a\",\"file\":\"a.jar\",\"url\":\"https://x/a.jar\",\"sha1\":\"" + "a".repeat(40) + "\"}]}";
        check(Manifest.parse(ok).serverPort() == 25570 && Manifest.parse(ok).serverHost().equals("h"), "Manifest: Port aus Adresse");
        check(fails(ok.replace("https://x/a.jar", "http://x/a.jar")), "Manifest: kein HTTP");
        check(fails(ok.replace("\"a.jar\"", "\"../a.jar\"")), "Manifest: kein Pfad im Dateinamen");
        check(fails(ok.replace("a".repeat(40), "a".repeat(39))), "Manifest: SHA-1 geprüft");
        check(fails(ok.replace("\"schema\":1", "\"schema\":2")), "Manifest: fremdes Schema");
    }

    private static boolean fails(String json) {
        try {
            Manifest.parse(json);
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static void selfUpdate() throws Exception {
        String base = Files.readString(repoRoot.resolve("manifest.json"));
        Manifest without = Manifest.parse(base);
        check(without.launcherPackage() == null || without.launcherPackage().file().endsWith(".msi"), "Update: Manifest ohne oder mit MSI lesbar");
        String with = base.replaceFirst("\"launcher\"\\s*:\\s*\\{", "\"launcher\": {\"installer\": {\"file\": \"Judica-Launcher-9.0.0.msi\", "
                + "\"url\": \"https://x/Judica-Launcher-9.0.0.msi\", \"sha1\": \"" + "b".repeat(40) + "\"},");
        check(Manifest.parse(with).launcherPackage().sha1().equals("b".repeat(40)), "Update: MSI-Eintrag gelesen");
        check(fails(with.replace("https://x/Judica", "http://x/Judica")), "Update: kein HTTP");
        check(fails(with.replace("9.0.0.msi\", \"url", "9.0.0.exe\", \"url")), "Update: nur MSI");
        Path local = Path.of("C:\\Users\\a\\AppData\\Local");
        check(Updater.installed(local.resolve("Judica Launcher").resolve("Judica Launcher.exe"), local), "Update: installierte Fassung erkannt");
        check(!Updater.installed(Path.of("C:\\Spiele\\Judica Launcher\\Judica Launcher.exe"), local), "Update: portable Fassung bleibt unberührt");
        check(!Updater.installed(null, local), "Update: ohne Startprogramm kein Update");
        String script = Updater.script(4711, Path.of("C:\\u\\100% x\\a.msi"), Path.of("C:\\L\\Judica Launcher.exe"),
                Path.of("C:\\u\\a.log"), Path.of("C:\\u\\a.result"));
        check(script.contains("\"PID eq 4711\"") && script.contains("msiexec /i \"C:\\u\\100%% x\\a.msi\" /qn")
                && script.contains("start \"\" \"C:\\L\\Judica Launcher.exe\"") && script.contains("\r\n"), "Update: Skript wartet, installiert still, startet neu");
    }

    private static void versionsCompare() {
        check(Manifest.compareVersions("1.10.0", "1.9.3") > 0, "Versionen: numerisch");
        check(Manifest.compareVersions("1.0.0", "1.0") == 0, "Versionen: fehlende Teile = 0");
        check(Manifest.compareVersions("0.26.0", "0.27.0") < 0, "Versionen: kleiner");
    }

    private static void varIntRoundTrip() throws Exception {
        for (int v : new int[]{0, 1, 127, 128, 25565, -1}) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            ServerPing.writeVarInt(b, v);
            int back = ServerPing.readVarInt(new DataInputStream(new ByteArrayInputStream(b.toByteArray())));
            check(back == v, "VarInt " + v);
        }
    }

    private static void profileWrittenNextToOthers() throws Exception {
        Path tmp = Files.createTempDirectory("judica-selftest");
        try {
            Path mc = tmp.resolve(".minecraft");
            Files.createDirectories(mc);
            Files.writeString(mc.resolve("launcher_profiles.json"),
                    "{\"profiles\":{\"abc\":{\"name\":\"Mein Profil\",\"type\":\"custom\"}},\"settings\":{\"x\":1},\"version\":3}");
            Env env = new Env(mc, tmp.resolve(".judica"));
            Installer installer = new Installer(env, new Http(Env.VERSION));
            Manifest m = Manifest.parse(Files.readString(repoRoot.resolve("manifest.json")));
            Installer.Progress quiet = new Installer.Progress() {
                @Override
                public void step(String text, double fraction) {
                }

                @Override
                public void log(String line) {
                }
            };
            installer.writeProfile(m, 6, "Furnace", quiet);
            installer.writeProfile(m, 4, "Furnace", quiet);
            Map<String, Object> root = Json.object(Files.readString(mc.resolve("launcher_profiles.json")));
            Map<String, Object> profiles = Json.obj(root, "profiles");
            check(profiles.containsKey("abc") && profiles.containsKey(Installer.PROFILE_KEY), "Profil: eigenes Profil neben fremdem");
            Map<String, Object> p = Json.obj(profiles, Installer.PROFILE_KEY);
            check(m.fabricVersionId().equals(p.get("lastVersionId")), "Profil: Fabric-Version gewählt");
            check(String.valueOf(p.get("javaArgs")).startsWith("-Xmx4G "), "Profil: Arbeitsspeicher aktualisiert");
            check(env.gameDir().toString().equals(p.get("gameDir")), "Profil: eigener Spielordner");
            check(root.containsKey("settings") && root.get("version") instanceof Json.Num, "Profil: andere Felder bleiben");
            check(Files.isRegularFile(mc.resolve("launcher_profiles.json.vor-judica")), "Profil: Sicherung angelegt");
            check(Files.readString(mc.resolve("launcher_profiles.json.vor-judica")).contains("Mein Profil")
                    && !Files.readString(mc.resolve("launcher_profiles.json.vor-judica")).contains("judica\""), "Profil: Sicherung ist der Originalstand");
            installer.ensureServerList(m, quiet);
            java.util.Properties sp = new java.util.Properties();
            try (var in = Files.newBufferedReader(env.gameDir().resolve("config").resolve("judica-server.properties"), StandardCharsets.UTF_8)) {
                sp.load(in);
            }
            check(m.serverAddress().equals(sp.getProperty("address")) && m.serverName().equals(sp.getProperty("name")),
                    "Serverdatei: SPIELEN kennt den Server (" + sp + ")");
            check(Files.isRegularFile(env.gameDir().resolve("servers.dat")), "Serverdatei: Serverliste daneben");
            java.util.Properties odd = new java.util.Properties();
            odd.load(new java.io.StringReader("v=" + Installer.escape("Ä\\b\nc=d")));
            check("Ä\\b\nc=d".equals(odd.getProperty("v")), "Serverdatei: Sonderzeichen kommen unverändert zurück");
        } finally {
            try (var walk = Files.walk(tmp)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
            }
        }
    }
}
