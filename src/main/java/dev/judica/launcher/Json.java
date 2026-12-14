package dev.judica.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small JSON reader and writer without dependencies. Objects keep their key order (so rewriting the Minecraft Launcher's
 * {@code launcher_profiles.json} changes only what we touch), numbers keep their original text.
 */
public final class Json {
    /** A number exactly as it was written. */
    public record Num(String raw) {
        public int intValue() {
            return (int) Double.parseDouble(raw);
        }
    }

    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        Json p = new Json(text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != p.s.length()) throw p.error("Unerwartete Zeichen am Ende");
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(String text) {
        Object v = parse(text);
        if (!(v instanceof Map)) throw new IllegalArgumentException("JSON-Objekt erwartet");
        return (Map<String, Object>) v;
    }

    private Object value() {
        if (i >= s.length()) throw error("Unerwartetes Ende");
        char c = s.charAt(i);
        switch (c) {
            case '{' -> {
                return obj();
            }
            case '[' -> {
                return arr();
            }
            case '"' -> {
                return str();
            }
            case 't' -> {
                lit("true");
                return Boolean.TRUE;
            }
            case 'f' -> {
                lit("false");
                return Boolean.FALSE;
            }
            case 'n' -> {
                lit("null");
                return null;
            }
            default -> {
                if (c == '-' || (c >= '0' && c <= '9')) return num();
                throw error("Unerwartetes Zeichen '" + c + "'");
            }
        }
    }

    private Map<String, Object> obj() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        ws();
        if (peek('}')) {
            i++;
            return m;
        }
        while (true) {
            ws();
            if (!peek('"')) throw error("Schlüssel erwartet");
            String k = str();
            ws();
            expect(':');
            ws();
            m.put(k, value());
            ws();
            if (peek(',')) {
                i++;
                continue;
            }
            expect('}');
            return m;
        }
    }

    private List<Object> arr() {
        List<Object> l = new ArrayList<>();
        i++;
        ws();
        if (peek(']')) {
            i++;
            return l;
        }
        while (true) {
            ws();
            l.add(value());
            ws();
            if (peek(',')) {
                i++;
                continue;
            }
            expect(']');
            return l;
        }
    }

    private String str() {
        expect('"');
        StringBuilder b = new StringBuilder();
        while (true) {
            if (i >= s.length()) throw error("Unbeendete Zeichenkette");
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') {
                b.append(c);
                continue;
            }
            char e = s.charAt(i++);
            switch (e) {
                case '"', '\\', '/' -> b.append(e);
                case 'b' -> b.append('\b');
                case 'f' -> b.append('\f');
                case 'n' -> b.append('\n');
                case 'r' -> b.append('\r');
                case 't' -> b.append('\t');
                case 'u' -> {
                    b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    i += 4;
                }
                default -> throw error("Ungültiges Escape");
            }
        }
    }

    private Num num() {
        int start = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        String raw = s.substring(start, i);
        Double.parseDouble(raw);
        return new Num(raw);
    }

    private void lit(String word) {
        if (!s.startsWith(word, i)) throw error(word + " erwartet");
        i += word.length();
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private boolean peek(char c) {
        return i < s.length() && s.charAt(i) == c;
    }

    private void expect(char c) {
        if (!peek(c)) throw error("'" + c + "' erwartet");
        i++;
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException("JSON: " + msg + " (Zeichen " + i + ")");
    }

    /** Pretty-printed with two spaces, like the Minecraft Launcher writes its files. */
    public static String write(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v, 0);
        return b.append('\n').toString();
    }

    private static void write(StringBuilder b, Object v, int depth) {
        if (v == null) {
            b.append("null");
        } else if (v instanceof String str) {
            quote(b, str);
        } else if (v instanceof Num n) {
            b.append(n.raw());
        } else if (v instanceof Number n) {
            b.append(n);
        } else if (v instanceof Boolean bool) {
            b.append(bool);
        } else if (v instanceof Map<?, ?> m) {
            if (m.isEmpty()) {
                b.append("{}");
                return;
            }
            b.append("{\n");
            int k = 0;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                indent(b, depth + 1);
                quote(b, String.valueOf(e.getKey()));
                b.append(" : ");
                write(b, e.getValue(), depth + 1);
                if (++k < m.size()) b.append(',');
                b.append('\n');
            }
            indent(b, depth);
            b.append('}');
        } else if (v instanceof List<?> l) {
            if (l.isEmpty()) {
                b.append("[]");
                return;
            }
            b.append("[\n");
            for (int k = 0; k < l.size(); k++) {
                indent(b, depth + 1);
                write(b, l.get(k), depth + 1);
                if (k + 1 < l.size()) b.append(',');
                b.append('\n');
            }
            indent(b, depth);
            b.append(']');
        } else {
            throw new IllegalArgumentException("Nicht als JSON schreibbar: " + v.getClass());
        }
    }

    private static void indent(StringBuilder b, int depth) {
        b.append("  ".repeat(depth));
    }

    private static void quote(StringBuilder b, String str) {
        b.append('"');
        for (int k = 0; k < str.length(); k++) {
            char c = str.charAt(k);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        b.append('"');
    }

    // --- small helpers for reading parsed values -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (!(v instanceof Map)) throw new IllegalArgumentException("Feld '" + key + "' fehlt oder ist kein Objekt");
        return (Map<String, Object>) v;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (!(v instanceof List)) throw new IllegalArgumentException("Feld '" + key + "' fehlt oder ist keine Liste");
        return (List<Object>) v;
    }

    public static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (!(v instanceof String str) || str.isBlank()) throw new IllegalArgumentException("Feld '" + key + "' fehlt");
        return str;
    }

    public static String str(Map<String, Object> m, String key, String fallback) {
        Object v = m.get(key);
        return v instanceof String str && !str.isBlank() ? str : fallback;
    }
}
