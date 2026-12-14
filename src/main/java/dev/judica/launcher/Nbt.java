package dev.judica.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Uncompressed NBT, enough to read and write Minecraft's {@code servers.dat} without losing entries the player added. Every tag
 * type is read and written back unchanged.
 */
public final class Nbt {
    public static final byte END = 0, BYTE = 1, SHORT = 2, INT = 3, LONG = 4, FLOAT = 5, DOUBLE = 6, BYTE_ARRAY = 7, STRING = 8,
            LIST = 9, COMPOUND = 10, INT_ARRAY = 11, LONG_ARRAY = 12;

    /** One tag: its type and value (a compound is a {@code Map<String, Tag>}, a list a {@link ListValue}). */
    public record Tag(byte type, Object value) {
        public static Tag string(String s) {
            return new Tag(STRING, s);
        }

        public static Tag compound(Map<String, Tag> m) {
            return new Tag(COMPOUND, m);
        }

        @SuppressWarnings("unchecked")
        public Map<String, Tag> asCompound() {
            if (type != COMPOUND) throw new IllegalStateException("Kein Compound");
            return (Map<String, Tag>) value;
        }
    }

    public record ListValue(byte elementType, List<Tag> items) {
    }

    private Nbt() {
    }

    /** Reads a root compound (its name is ignored). */
    public static Map<String, Tag> read(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        byte type = in.readByte();
        if (type != COMPOUND) throw new IOException("NBT: Wurzel ist kein Compound");
        in.readUTF();
        return new Tag(COMPOUND, readPayload(in, COMPOUND, 0)).asCompound();
    }

    public static byte[] write(Map<String, Tag> root) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(COMPOUND);
        out.writeUTF("");
        writePayload(out, Tag.compound(root));
        out.flush();
        return bytes.toByteArray();
    }

    private static Object readPayload(DataInputStream in, byte type, int depth) throws IOException {
        if (depth > 64) throw new IOException("NBT zu tief verschachtelt");
        switch (type) {
            case BYTE:
                return in.readByte();
            case SHORT:
                return in.readShort();
            case INT:
                return in.readInt();
            case LONG:
                return in.readLong();
            case FLOAT:
                return in.readFloat();
            case DOUBLE:
                return in.readDouble();
            case BYTE_ARRAY: {
                byte[] a = new byte[checkedLength(in.readInt())];
                in.readFully(a);
                return a;
            }
            case STRING:
                return in.readUTF();
            case LIST: {
                byte element = in.readByte();
                int n = checkedLength(in.readInt());
                List<Tag> items = new ArrayList<>(Math.min(n, 1024));
                for (int k = 0; k < n; k++) items.add(new Tag(element, readPayload(in, element, depth + 1)));
                return new ListValue(element, items);
            }
            case COMPOUND: {
                Map<String, Tag> m = new LinkedHashMap<>();
                while (true) {
                    byte t = in.readByte();
                    if (t == END) return m;
                    String name = in.readUTF();
                    m.put(name, new Tag(t, readPayload(in, t, depth + 1)));
                }
            }
            case INT_ARRAY: {
                int[] a = new int[checkedLength(in.readInt())];
                for (int k = 0; k < a.length; k++) a[k] = in.readInt();
                return a;
            }
            case LONG_ARRAY: {
                long[] a = new long[checkedLength(in.readInt())];
                for (int k = 0; k < a.length; k++) a[k] = in.readLong();
                return a;
            }
            default:
                throw new IOException("NBT: unbekannter Typ " + type);
        }
    }

    private static int checkedLength(int n) throws IOException {
        if (n < 0 || n > 16_000_000) throw new IOException("NBT: ungültige Länge " + n);
        return n;
    }

    @SuppressWarnings("unchecked")
    private static void writePayload(DataOutputStream out, Tag tag) throws IOException {
        switch (tag.type()) {
            case BYTE -> out.writeByte((Byte) tag.value());
            case SHORT -> out.writeShort((Short) tag.value());
            case INT -> out.writeInt((Integer) tag.value());
            case LONG -> out.writeLong((Long) tag.value());
            case FLOAT -> out.writeFloat((Float) tag.value());
            case DOUBLE -> out.writeDouble((Double) tag.value());
            case BYTE_ARRAY -> {
                byte[] a = (byte[]) tag.value();
                out.writeInt(a.length);
                out.write(a);
            }
            case STRING -> out.writeUTF((String) tag.value());
            case LIST -> {
                ListValue l = (ListValue) tag.value();
                out.writeByte(l.items().isEmpty() && l.elementType() == END ? END : l.elementType());
                out.writeInt(l.items().size());
                for (Tag t : l.items()) writePayload(out, t);
            }
            case COMPOUND -> {
                for (Map.Entry<String, Tag> e : ((Map<String, Tag>) tag.value()).entrySet()) {
                    out.writeByte(e.getValue().type());
                    out.writeUTF(e.getKey());
                    writePayload(out, e.getValue());
                }
                out.writeByte(END);
            }
            case INT_ARRAY -> {
                int[] a = (int[]) tag.value();
                out.writeInt(a.length);
                for (int v : a) out.writeInt(v);
            }
            case LONG_ARRAY -> {
                long[] a = (long[]) tag.value();
                out.writeInt(a.length);
                for (long v : a) out.writeLong(v);
            }
            default -> throw new IOException("NBT: unbekannter Typ " + tag.type());
        }
    }

    /**
     * Makes sure {@code servers.dat} lists the server: an entry with the same address gets the current name, otherwise a new entry
     * goes to the top of the list. Other entries stay as they are.
     *
     * @return the new file content
     */
    public static byte[] ensureServer(byte[] existing, String name, String address) throws IOException {
        Map<String, Tag> root = existing == null || existing.length == 0 ? new LinkedHashMap<>() : read(existing);
        Tag serversTag = root.get("servers");
        List<Tag> servers = new ArrayList<>();
        if (serversTag != null && serversTag.type() == LIST) {
            ListValue l = (ListValue) serversTag.value();
            if (l.elementType() == COMPOUND) servers.addAll(l.items());
        }
        boolean found = false;
        for (Tag t : servers) {
            Map<String, Tag> entry = t.asCompound();
            Tag ip = entry.get("ip");
            if (ip != null && ip.type() == STRING && address.equalsIgnoreCase((String) ip.value())) {
                entry.put("name", Tag.string(name));
                found = true;
            }
        }
        if (!found) {
            Map<String, Tag> entry = new LinkedHashMap<>();
            entry.put("name", Tag.string(name));
            entry.put("ip", Tag.string(address));
            servers.add(0, Tag.compound(entry));
        }
        root.put("servers", new Tag(LIST, new ListValue(COMPOUND, servers)));
        return write(root);
    }

    /** The addresses listed in a {@code servers.dat}, in order. */
    public static List<String> serverAddresses(byte[] data) throws IOException {
        List<String> out = new ArrayList<>();
        Tag serversTag = read(data).get("servers");
        if (serversTag == null || serversTag.type() != LIST) return out;
        for (Tag t : ((ListValue) serversTag.value()).items()) {
            Tag ip = t.asCompound().get("ip");
            if (ip != null && ip.type() == STRING) out.add((String) ip.value());
        }
        return out;
    }
}
