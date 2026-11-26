package neotinkers.bridge.translator.toml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small TOML reader, enough for Forge and NeoForge mod metadata files.
 * Produces insertion ordered {@code Map<String, Object>} trees: tables are maps, arrays are lists,
 * strings, longs, doubles and booleans are boxed values, dates and times are kept as strings.
 * Deliberately lenient where real world mods.toml files are sloppy: a redefined key simply replaces
 * the old value instead of failing the whole file.
 */
public final class Toml {
    private final String src;
    private int pos;
    private int line = 1;

    private Toml(String src) {
        this.src = src;
    }

    /** Parses a TOML document. */
    public static Map<String, Object> parse(String text) throws TomlException {
        String s = text;
        if (!s.isEmpty() && s.charAt(0) == '﻿') {
            s = s.substring(1);
        }
        return new Toml(s).document();
    }

    private Map<String, Object> document() throws TomlException {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> current = root;
        while (true) {
            skipWsCommentsNewlines();
            if (eof()) {
                return root;
            }
            char c = peek();
            if (c == '[') {
                boolean array = peekAt(1) == '[';
                pos += array ? 2 : 1;
                skipInlineWs();
                List<String> key = keyPath();
                skipInlineWs();
                expect(']');
                if (array) {
                    expect(']');
                }
                endOfLine();
                current = array ? appendArrayTable(root, key) : openTable(root, key);
            } else {
                List<String> key = keyPath();
                skipInlineWs();
                expect('=');
                skipInlineWs();
                Object value = value();
                putDotted(current, key, value);
                endOfLine();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> openTable(Map<String, Object> root, List<String> key) throws TomlException {
        Map<String, Object> t = root;
        for (String k : key) {
            Object o = t.get(k);
            if (o instanceof List<?> l && !l.isEmpty() && l.get(l.size() - 1) instanceof Map) {
                t = (Map<String, Object>) l.get(l.size() - 1);
            } else if (o instanceof Map) {
                t = (Map<String, Object>) o;
            } else {
                Map<String, Object> n = new LinkedHashMap<>();
                t.put(k, n);
                t = n;
            }
        }
        return t;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> appendArrayTable(Map<String, Object> root, List<String> key) throws TomlException {
        Map<String, Object> parent = openTable(root, key.subList(0, key.size() - 1));
        String last = key.get(key.size() - 1);
        Object o = parent.get(last);
        List<Object> list;
        if (o instanceof List<?>) {
            list = (List<Object>) o;
        } else {
            list = new ArrayList<>();
            parent.put(last, list);
        }
        Map<String, Object> n = new LinkedHashMap<>();
        list.add(n);
        return n;
    }

    @SuppressWarnings("unchecked")
    private static void putDotted(Map<String, Object> table, List<String> key, Object value) {
        Map<String, Object> t = table;
        for (int i = 0; i < key.size() - 1; i++) {
            Object o = t.get(key.get(i));
            if (o instanceof Map) {
                t = (Map<String, Object>) o;
            } else {
                Map<String, Object> n = new LinkedHashMap<>();
                t.put(key.get(i), n);
                t = n;
            }
        }
        t.put(key.get(key.size() - 1), value);
    }

    private List<String> keyPath() throws TomlException {
        List<String> parts = new ArrayList<>();
        while (true) {
            skipInlineWs();
            parts.add(simpleKey());
            skipInlineWs();
            if (!eof() && peek() == '.') {
                pos++;
            } else {
                return parts;
            }
        }
    }

    private String simpleKey() throws TomlException {
        if (eof()) {
            throw error("expected key");
        }
        char c = peek();
        if (c == '"') {
            return basicString();
        }
        if (c == '\'') {
            return literalString();
        }
        int start = pos;
        while (!eof()) {
            char k = peek();
            if (Character.isLetterOrDigit(k) || k == '_' || k == '-') {
                pos++;
            } else {
                break;
            }
        }
        if (start == pos) {
            throw error("expected key, found '" + c + "'");
        }
        return src.substring(start, pos);
    }

    private Object value() throws TomlException {
        if (eof()) {
            throw error("expected value");
        }
        char c = peek();
        switch (c) {
            case '"':
                return src.startsWith("\"\"\"", pos) ? multilineBasic() : basicString();
            case '\'':
                return src.startsWith("'''", pos) ? multilineLiteral() : literalString();
            case '[':
                return array();
            case '{':
                return inlineTable();
            case 't':
                if (src.startsWith("true", pos)) {
                    pos += 4;
                    return Boolean.TRUE;
                }
                break;
            case 'f':
                if (src.startsWith("false", pos)) {
                    pos += 5;
                    return Boolean.FALSE;
                }
                break;
            default:
                break;
        }
        return scalar();
    }

    /** numbers, dates and the special floats; anything unrecognised is kept as a raw string */
    private Object scalar() throws TomlException {
        int start = pos;
        while (!eof()) {
            char c = peek();
            if (c == ',' || c == ']' || c == '}' || c == '#' || c == '\n' || c == '\r') {
                break;
            }
            // a space is allowed inside a date time ("1979-05-27 07:32:00")
            if ((c == ' ' || c == '\t') && !(pos + 1 < src.length() && Character.isDigit(src.charAt(pos + 1))
                    && pos - start == 10 && src.charAt(start + 4) == '-')) {
                break;
            }
            pos++;
        }
        String raw = src.substring(start, pos).trim();
        if (raw.isEmpty()) {
            throw error("expected value");
        }
        String n = raw.replace("_", "");
        try {
            if (n.startsWith("0x")) {
                return Long.parseLong(n.substring(2), 16);
            }
            if (n.startsWith("0o")) {
                return Long.parseLong(n.substring(2), 8);
            }
            if (n.startsWith("0b")) {
                return Long.parseLong(n.substring(2), 2);
            }
            switch (n) {
                case "inf", "+inf":
                    return Double.POSITIVE_INFINITY;
                case "-inf":
                    return Double.NEGATIVE_INFINITY;
                case "nan", "+nan", "-nan":
                    return Double.NaN;
                default:
                    break;
            }
            if (n.matches("[+-]?\\d+")) {
                return Long.parseLong(n);
            }
            if (n.matches("[+-]?(\\d+)(\\.\\d+)?([eE][+-]?\\d+)?")) {
                return Double.parseDouble(n);
            }
        } catch (NumberFormatException e) {
            // fall through: keep as raw text
        }
        return raw;
    }

    private List<Object> array() throws TomlException {
        expect('[');
        List<Object> out = new ArrayList<>();
        while (true) {
            skipWsCommentsNewlines();
            if (eof()) {
                throw error("unterminated array");
            }
            if (peek() == ']') {
                pos++;
                return out;
            }
            out.add(value());
            skipWsCommentsNewlines();
            if (!eof() && peek() == ',') {
                pos++;
            } else if (!eof() && peek() == ']') {
                pos++;
                return out;
            } else {
                throw error("expected ',' or ']' in array");
            }
        }
    }

    private Map<String, Object> inlineTable() throws TomlException {
        expect('{');
        Map<String, Object> out = new LinkedHashMap<>();
        while (true) {
            skipWsCommentsNewlines();
            if (eof()) {
                throw error("unterminated inline table");
            }
            if (peek() == '}') {
                pos++;
                return out;
            }
            List<String> key = keyPath();
            skipInlineWs();
            expect('=');
            skipInlineWs();
            putDotted(out, key, value());
            skipWsCommentsNewlines();
            if (!eof() && peek() == ',') {
                pos++;
            } else if (!eof() && peek() == '}') {
                pos++;
                return out;
            } else {
                throw error("expected ',' or '}' in inline table");
            }
        }
    }

    private String basicString() throws TomlException {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (eof()) {
                throw error("unterminated string");
            }
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\n') {
                throw error("newline in string");
            }
            if (c == '\\') {
                escape(sb);
            } else {
                sb.append(c);
            }
        }
    }

    private String multilineBasic() throws TomlException {
        pos += 3;
        skipFirstNewline();
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (eof()) {
                throw error("unterminated multi-line string");
            }
            if (src.startsWith("\"\"\"", pos)) {
                pos += 3;
                // up to two extra quotes directly before the closing delimiter belong to the content
                while (!eof() && peek() == '"' && sb.length() < Integer.MAX_VALUE) {
                    sb.append('"');
                    pos++;
                }
                return sb.toString();
            }
            char c = src.charAt(pos++);
            if (c == '\n') {
                line++;
            }
            if (c == '\\') {
                int save = pos;
                while (!eof() && (peek() == ' ' || peek() == '\t' || peek() == '\r')) {
                    pos++;
                }
                if (!eof() && peek() == '\n') {
                    // line ending backslash: trim all following whitespace and newlines
                    while (!eof() && Character.isWhitespace(peek())) {
                        if (peek() == '\n') {
                            line++;
                        }
                        pos++;
                    }
                    continue;
                }
                pos = save;
                escape(sb);
            } else {
                sb.append(c);
            }
        }
    }

    private String literalString() throws TomlException {
        expect('\'');
        int start = pos;
        while (true) {
            if (eof()) {
                throw error("unterminated literal string");
            }
            char c = src.charAt(pos);
            if (c == '\'') {
                String s = src.substring(start, pos);
                pos++;
                return s;
            }
            if (c == '\n') {
                throw error("newline in literal string");
            }
            pos++;
        }
    }

    private String multilineLiteral() throws TomlException {
        pos += 3;
        skipFirstNewline();
        int start = pos;
        int end = src.indexOf("'''", pos);
        if (end < 0) {
            throw error("unterminated multi-line literal string");
        }
        while (end + 3 < src.length() && src.charAt(end + 3) == '\'') {
            end++;
        }
        String s = src.substring(start, end);
        line += (int) s.chars().filter(ch -> ch == '\n').count();
        pos = end + 3;
        return s;
    }

    private void skipFirstNewline() {
        if (src.startsWith("\r\n", pos)) {
            pos += 2;
            line++;
        } else if (!eof() && peek() == '\n') {
            pos++;
            line++;
        }
    }

    private void escape(StringBuilder sb) throws TomlException {
        if (eof()) {
            throw error("bad escape");
        }
        char e = src.charAt(pos++);
        switch (e) {
            case 'b' -> sb.append('\b');
            case 't' -> sb.append('\t');
            case 'n' -> sb.append('\n');
            case 'f' -> sb.append('\f');
            case 'r' -> sb.append('\r');
            case 'e' -> sb.append('\u001B');
            case '"' -> sb.append('"');
            case '\\' -> sb.append('\\');
            case 'u' -> sb.appendCodePoint(hex(4));
            case 'U' -> sb.appendCodePoint(hex(8));
            default -> {
                // lenient: keep unknown escapes verbatim (common in hand written descriptions)
                sb.append('\\').append(e);
            }
        }
    }

    private int hex(int n) throws TomlException {
        if (pos + n > src.length()) {
            throw error("bad unicode escape");
        }
        try {
            int v = Integer.parseInt(src.substring(pos, pos + n), 16);
            pos += n;
            return v;
        } catch (NumberFormatException ex) {
            throw error("bad unicode escape");
        }
    }

    private void endOfLine() throws TomlException {
        skipInlineWs();
        if (eof()) {
            return;
        }
        char c = peek();
        if (c == '#') {
            skipComment();
            return;
        }
        if (c == '\n' || c == '\r') {
            return;
        }
        throw error("unexpected '" + c + "' after value");
    }

    private void skipWsCommentsNewlines() {
        while (!eof()) {
            char c = peek();
            if (c == '\n') {
                line++;
                pos++;
            } else if (c == ' ' || c == '\t' || c == '\r') {
                pos++;
            } else if (c == '#') {
                skipComment();
            } else {
                return;
            }
        }
    }

    private void skipComment() {
        while (!eof() && peek() != '\n') {
            pos++;
        }
    }

    private void skipInlineWs() {
        while (!eof() && (peek() == ' ' || peek() == '\t')) {
            pos++;
        }
    }

    private void expect(char c) throws TomlException {
        if (eof() || peek() != c) {
            throw error("expected '" + c + "'");
        }
        pos++;
    }

    private boolean eof() {
        return pos >= src.length();
    }

    private char peek() {
        return src.charAt(pos);
    }

    private char peekAt(int off) {
        return pos + off < src.length() ? src.charAt(pos + off) : '\0';
    }

    private TomlException error(String msg) {
        return new TomlException("line " + line + ": " + msg);
    }

    /** Thrown for input that cannot be read even leniently. */
    public static final class TomlException extends Exception {
        public TomlException(String message) {
            super(message);
        }
    }
}
