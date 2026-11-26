package neotinkers.bridge.translator.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/** JSON helpers: lenient parsing (comments, trailing commas) and stable pretty printing. */
public final class Json {
    private static final Pattern TRAILING_COMMA = Pattern.compile(",(\\s*[}\\]])");
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    private Json() {
    }

    /** Parses JSON, tolerating comments and trailing commas. Empty if the text is not JSON at all. */
    public static Optional<JsonElement> parseLenient(byte[] data) {
        return parseLenient(new String(data, StandardCharsets.UTF_8));
    }

    public static Optional<JsonElement> parseLenient(String text) {
        String s = text.startsWith("﻿") ? text.substring(1) : text;
        try {
            return Optional.of(JsonParser.parseString(s));
        } catch (RuntimeException strict) {
            try {
                JsonReader r = new JsonReader(new StringReader(TRAILING_COMMA.matcher(s).replaceAll("$1")));
                r.setLenient(true);
                return Optional.of(JsonParser.parseReader(r));
            } catch (RuntimeException lenient) {
                return Optional.empty();
            }
        }
    }

    public static Optional<JsonObject> parseObject(byte[] data) {
        return parseLenient(data).filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject);
    }

    public static String pretty(JsonElement e) {
        return PRETTY.toJson(e);
    }

    public static String compact(JsonElement e) {
        return COMPACT.toJson(e);
    }

    public static Gson gson() {
        return PRETTY;
    }

    /** String member or null. */
    public static String str(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    /** True when the element is a JSON string. */
    public static boolean isString(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    public static JsonArray array(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    public static JsonObject obj(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    public static JsonPrimitive prim(String s) {
        return new JsonPrimitive(s);
    }
}
