package dev.judica.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.LongConsumer;

/** HTTPS downloads. Files are written next to the target, checked against their SHA-1 and only then moved into place. */
public final class Http {
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final String userAgent;

    public Http(String launcherVersion) {
        this.userAgent = "JudicaLauncher/" + launcherVersion;
    }

    private HttpRequest request(String url) {
        if (!url.startsWith("https://")) throw new IllegalArgumentException("Nur HTTPS erlaubt: " + url);
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).header("User-Agent", userAgent)
                .header("Cache-Control", "no-cache").GET().build();
    }

    public String text(String url) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = client.send(request(url), HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode() + " für " + url);
        return new String(r.body(), StandardCharsets.UTF_8);
    }

    /** Downloads {@code url} to {@code target}; fails (and leaves {@code target} untouched) if the SHA-1 differs. */
    public void download(String url, Path target, String sha1, LongConsumer bytesRead) throws IOException, InterruptedException {
        HttpResponse<InputStream> r = client.send(request(url), HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) {
            r.body().close();
            throw new IOException("HTTP " + r.statusCode() + " für " + url);
        }
        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        MessageDigest md = sha1Digest();
        long total = 0;
        try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                out.write(buf, 0, n);
                md.update(buf, 0, n);
                total += n;
                if (bytesRead != null) bytesRead.accept(total);
            }
        } catch (IOException | InterruptedException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        String actual = HexFormat.of().formatHex(md.digest());
        if (sha1 != null && !actual.equalsIgnoreCase(sha1)) {
            Files.deleteIfExists(part);
            throw new IOException("Prüfsumme stimmt nicht für " + target.getFileName() + " (erwartet " + sha1 + ", erhalten " + actual + ")");
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public static String sha1(Path file) throws IOException {
        MessageDigest md = sha1Digest();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static MessageDigest sha1Digest() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
