# Judica: Trial of Gods – Launcher

Der Launcher zum Spielen von **Judica: Trial of Gods**, einem 24-Spieler-Survival-Battle-Royale auf Minecraft Java 26.3 (Fabric).

## Herunterladen

**[Neueste Version herunterladen](https://github.com/MyNameIsKillua/judica-launcher/releases/latest)**

- `Judica-Launcher-Setup-<version>.exe`: Installer (ohne Adminrechte, legt eine Verknüpfung auf dem Desktop und im Startmenü an)
- `Judica-Launcher-<version>-portable.zip`: ohne Installation, entpacken und `Judica Launcher.exe` starten

Windows zeigt beim ersten Start eventuell „Der Computer wurde durch Windows geschützt“, weil die EXE nicht signiert ist:
**Weitere Informationen → Trotzdem ausführen**.

## Voraussetzungen

1. **Minecraft: Java Edition** und der offizielle **Minecraft Launcher** (minecraft.net oder Xbox-App). Einmal starten und anmelden.
2. **[Tailscale](https://tailscale.com/download/windows)**: Der Server ist privat. Du brauchst eine Einladung vom Betreiber.

## Spielen

1. `Judica Launcher` starten und **SPIELEN** drücken.
2. Der Launcher lädt die Spieldaten von GitHub, prüft jede Datei per SHA-1 und richtet alles ein:
   - Fabric Loader für Minecraft 26.3,
   - die Mods (Fabric API und Judica) in einem eigenen Spielordner `%APPDATA%\.judica\game`, getrennt von allen anderen Installationen,
   - den Server in der Serverliste und für das Judica-Menü (`config/judica-server.properties`),
   - das Profil **„Judica: Trial of Gods“** im Minecraft Launcher.
3. Der Minecraft Launcher öffnet sich: „Judica: Trial of Gods“ wählen und **Spielen** drücken. Im Judica-Menü bringt dich **SPIELEN** direkt auf den Server (ab Mod 0.27.0).

Anmeldung und Spielstart laufen über den offiziellen Minecraft Launcher mit deinem eigenen Microsoft-Konto. Der Judica Launcher sieht keine Zugangsdaten.

## Updates

Neue Spielversionen kommen automatisch: Der Launcher liest bei jedem Start [`manifest.json`](manifest.json) und lädt geänderte Dateien nach.
Ab Version 1.2.0 aktualisiert sich auch der Launcher selbst: Beim Start lädt er eine neue Version (`Judica-Launcher-<v>.msi`, SHA-1 geprüft), schließt sich, installiert sie still für deinen Benutzer (keine Administratorrechte) und startet neu. Das gilt für die mit dem Setup installierte Fassung; die portable ZIP zeigt nur einen Hinweis mit Download-Link. Wer noch 1.0.0 oder 1.1.0 hat, installiert 1.2.0 einmal von Hand.

## Für den Betreiber

- **Neue Spielversion:** die neue `judica-<version>.jar` als Release `mod-<version>` hochladen (nicht als „latest“ markieren),
  in `manifest.json` Version, Dateiname, URL und SHA-1 eintragen, committen. Fertig, kein neuer Launcher nötig.
- **Launcher bauen:** `.\build.ps1` (JDK 21+ mit `jpackage`; für den Installer WiX 3 in `.tools\wix` oder im PATH).
  Der Build führt vorher die Selbsttests aus (`src/test`).
- **Neuer Launcher:** `VERSION` in `Env.java` erhöhen, `.\build.ps1`, Release `v<version>` mit Setup-EXE, MSI und ZIP als „latest“,
  dann in `manifest.json` unter `launcher` Version und `installer` (MSI-Name, URL, SHA-1 aus der Build-Ausgabe) eintragen und pushen.
  Installierte Launcher ab 1.2.0 aktualisieren sich damit beim nächsten Start selbst.

## Was der Launcher auf deinem PC verändert

| Ort | Was |
|---|---|
| `%APPDATA%\.judica\` | eigener Spielordner (Mods, Welten, Einstellungen, Logs) und Launcher-Daten |
| `%APPDATA%\.minecraft\versions\fabric-loader-…` | die Fabric-Version (wie der offizielle Fabric-Installer) |
| `%APPDATA%\.minecraft\launcher_profiles.json` | ein Profil „Judica: Trial of Gods“; vorher wird einmalig `launcher_profiles.json.vor-judica` als Sicherung angelegt |
