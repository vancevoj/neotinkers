package neotinkers.bridge.translator.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Reads stringified NBT (the {@code "nbt": "{...}"} form used by 1.20.1 recipe and advancement JSON) into a JSON
 * tree, the shape Minecraft's codecs produce for NBT through JsonOps: numbers lose their type suffix, byte, int and
 * long arrays become JSON arrays.
 */
final class Snbt {
    private final String s;
    private int p;

    private Snbt(String s) {
        this.s = s;
    }

    /** Parses SNBT; throws IllegalArgumentException on malformed input. */
    static JsonElement parse(String text) {
        Snbt r = new Snbt(text);
        JsonElement e = r.value();
        r.ws();
        if (r.p != r.s.length()) {
            throw new IllegalArgumentException("trailing data at " + r.p);
        }
        return e;
    }

    private JsonElement value() {
        ws();
        if (p >= s.length()) {
            throw new IllegalArgumentException("unexpected end");
        }
        char c = s.charAt(p);
        if (c == '{') {
            return compound();
        }
        if (c == '[') {
            return list();
        }
        if (c == '"' || c == '\'') {
            return new JsonPrimitive(quoted());
        }
        return scalar(bare());
    }

    private JsonObject compound() {
        p++;
        JsonObject o = new JsonObject();
        ws();
        if (peek() == '}') {
            p++;
            return o;
        }
        while (true) {
            ws();
            String key = peek() == '"' || peek() == '\'' ? quoted() : bare();
            ws();
            expect(':');
            o.add(key, value());
            ws();
            char c = next();
            if (c == '}') {
                return o;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected , or } at " + (p - 1));
            }
        }
    }

    private JsonArray list() {
        p++;
        JsonArray a = new JsonArray();
        ws();
        // typed arrays [B; ...], [I; ...], [L; ...]
        if (p + 1 < s.length() && s.charAt(p + 1) == ';' && "BIL".indexOf(s.charAt(p)) >= 0) {
            p += 2;
        }
        ws();
        if (peek() == ']') {
            p++;
            return a;
        }
        while (true) {
            a.add(value());
            ws();
            char c = next();
            if (c == ']') {
                return a;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected , or ] at " + (p - 1));
            }
        }
    }

    private String quoted() {
        char q = next();
        StringBuilder b = new StringBuilder();
        while (true) {
            if (p >= s.length()) {
                throw new IllegalArgumentException("unterminated string");
            }
            char c = next();
            if (c == q) {
                return b.toString();
            }
            if (c == '\\' && p < s.length()) {
                b.append(next());
            } else {
                b.append(c);
            }
        }
    }

    private String bare() {
        int start = p;
        while (p < s.length()) {
            char c = s.charAt(p);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == '+') {
                p++;
            } else {
                break;
            }
        }
        if (start == p) {
            throw new IllegalArgumentException("expected value at " + p);
        }
        return s.substring(start, p);
    }

    private static JsonElement scalar(String v) {
        if (v.equals("true")) {
            return new JsonPrimitive(true);
        }
        if (v.equals("false")) {
            return new JsonPrimitive(false);
        }
        String num = v;
        char last = Character.toLowerCase(v.charAt(v.length() - 1));
        if ("bslfd".indexOf(last) >= 0 && v.length() > 1) {
            num = v.substring(0, v.length() - 1);
        }
        try {
            if (num.matches("[+-]?\\d+")) {
                return new JsonPrimitive(Long.parseLong(num));
            }
            if (num.matches("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?")) {
                return new JsonPrimitive(Double.parseDouble(num));
            }
        } catch (NumberFormatException e) {
            // keep as string
        }
        return new JsonPrimitive(v);
    }

    private void ws() {
        while (p < s.length() && Character.isWhitespace(s.charAt(p))) {
            p++;
        }
    }

    private char peek() {
        if (p >= s.length()) {
            throw new IllegalArgumentException("unexpected end");
        }
        return s.charAt(p);
    }

    private char next() {
        char c = peek();
        p++;
        return c;
    }

    private void expect(char c) {
        if (next() != c) {
            throw new IllegalArgumentException("expected " + c + " at " + (p - 1));
        }
    }
}
