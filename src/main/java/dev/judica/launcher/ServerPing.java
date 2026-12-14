package dev.judica.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Minecraft's server list ping: asks the server how many players are online. Read-only, no login. */
public final class ServerPing {
    public record Result(int online, int max, String version, long millis) {
    }

    private ServerPing() {
    }

    public static Result ping(String host, int port, int timeoutMillis) throws IOException {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            OutputStream out = socket.getOutputStream();
            ByteArrayOutputStream hs = new ByteArrayOutputStream();
            hs.write(0x00);
            writeVarInt(hs, -1);
            byte[] h = host.getBytes(StandardCharsets.UTF_8);
            writeVarInt(hs, h.length);
            hs.write(h);
            hs.write((port >> 8) & 0xFF);
            hs.write(port & 0xFF);
            writeVarInt(hs, 1);
            ByteArrayOutputStream packet = new ByteArrayOutputStream();
            writeVarInt(packet, hs.size());
            hs.writeTo(packet);
            packet.write(new byte[]{1, 0});
            out.write(packet.toByteArray());
            out.flush();
            DataInputStream in = new DataInputStream(socket.getInputStream());
            int length = readVarInt(in);
            if (length <= 0 || length > 1 << 20) throw new IOException("Ungültige Antwort");
            if (readVarInt(in) != 0) throw new IOException("Unerwartetes Paket");
            int jsonLength = readVarInt(in);
            if (jsonLength <= 0 || jsonLength > 1 << 20) throw new IOException("Ungültige Antwort");
            byte[] json = new byte[jsonLength];
            in.readFully(json);
            Map<String, Object> status = Json.object(new String(json, StandardCharsets.UTF_8));
            Map<String, Object> players = Json.obj(status, "players");
            String version = status.get("version") instanceof Map<?, ?> v && v.get("name") instanceof String s ? s : "?";
            int online = players.get("online") instanceof Json.Num n ? n.intValue() : 0;
            int max = players.get("max") instanceof Json.Num n ? n.intValue() : 0;
            return new Result(online, max, version, (System.nanoTime() - start) / 1_000_000);
        }
    }

    static void writeVarInt(OutputStream out, int value) throws IOException {
        while (true) {
            if ((value & ~0x7F) == 0) {
                out.write(value);
                return;
            }
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
    }

    static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        for (int k = 0; k < 5; k++) {
            int b = in.readUnsignedByte();
            value |= (b & 0x7F) << (7 * k);
            if ((b & 0x80) == 0) return value;
        }
        throw new IOException("VarInt zu lang");
    }
}
