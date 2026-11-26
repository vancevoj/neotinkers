package neotinkers.bridge.translator.toml;

import java.util.List;
import java.util.Map;

/** Minimal TOML text builder used to synthesize neoforge.mods.toml. */
public final class TomlWriter {
    private final StringBuilder sb = new StringBuilder();

    public TomlWriter comment(String text) {
        for (String l : text.split("\n", -1)) {
            sb.append("# ").append(l).append('\n');
        }
        return this;
    }

    public TomlWriter blank() {
        sb.append('\n');
        return this;
    }

    public TomlWriter table(String header) {
        sb.append('[').append(header).append("]\n");
        return this;
    }

    public TomlWriter arrayTable(String header) {
        sb.append("[[").append(header).append("]]\n");
        return this;
    }

    /** Writes {@code key = value}; null values are skipped. */
    public TomlWriter kv(String key, Object value) {
        if (value != null) {
            sb.append(key(key)).append(" = ").append(value(value)).append('\n');
        }
        return this;
    }

    @Override
    public String toString() {
        return sb.toString();
    }

    /** Formats a key, quoting it when it is not a bare key. */
    public static String key(String k) {
        return k.matches("[A-Za-z0-9_-]+") ? k : quote(k);
    }

    /** Formats a value as TOML. Supports strings, numbers, booleans, lists and maps (inline tables). */
    public static String value(Object v) {
        if (v instanceof String s) {
            return s.contains("\n") ? multiline(s) : quote(s);
        }
        if (v instanceof Boolean || v instanceof Long || v instanceof Integer) {
            return v.toString();
        }
        if (v instanceof Double d) {
            if (d.isNaN()) {
                return "nan";
            }
            if (d.isInfinite()) {
                return d > 0 ? "inf" : "-inf";
            }
            return d.toString();
        }
        if (v instanceof List<?> l) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) {
                b.append(i == 0 ? "" : ", ").append(value(l.get(i)));
            }
            return b.append(']').toString();
        }
        if (v instanceof Map<?, ?> m) {
            StringBuilder b = new StringBuilder("{");
            int i = 0;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                b.append(i++ == 0 ? " " : ", ").append(key(String.valueOf(e.getKey()))).append(" = ").append(value(e.getValue()));
            }
            return b.append(m.isEmpty() ? "}" : " }").toString();
        }
        return quote(String.valueOf(v));
    }

    /** Basic string with escapes. */
    public static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        b.append(String.format("\\u%04X", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.append('"').toString();
    }

    private static String multiline(String s) {
        String body = s.replace("\\", "\\\\").replace("\"\"\"", "\\\"\\\"\\\"").replace("\r", "");
        return "\"\"\"\n" + body + "\"\"\"";
    }
}
