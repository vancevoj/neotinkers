package neotinkers.bridge.translator;

import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.toml.TomlWriter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TomlTest {
    @Test
    @SuppressWarnings("unchecked")
    void parsesModsTomlFeatures() throws Exception {
        Map<String, Object> t = Toml.parse(TestJars.MODS_TOML + """
                [modproperties.testaddon]
                inline = { a = 1, b = "two", c = [true, false] }
                hex = 0x1F
                float = 1.5e3
                dotted.key = 'literal \\n kept'
                multi = \"\"\"
                one \\
                   two\"\"\"
                """);
        assertEquals("javafml", t.get("modLoader"));
        List<Map<String, Object>> mods = (List<Map<String, Object>>) t.get("mods");
        assertEquals("testaddon", mods.get(0).get("modId"));
        assertEquals("A test addon.\n", mods.get(0).get("description"));
        Map<String, Object> deps = (Map<String, Object>) t.get("dependencies");
        assertEquals(4, ((List<?>) deps.get("testaddon")).size());
        Map<String, Object> props = (Map<String, Object>) ((Map<String, Object>) t.get("modproperties")).get("testaddon");
        Map<String, Object> inline = (Map<String, Object>) props.get("inline");
        assertEquals(1L, inline.get("a"));
        assertEquals(List.of(true, false), inline.get("c"));
        assertEquals(31L, props.get("hex"));
        assertEquals(1500.0, props.get("float"));
        assertEquals("literal \\n kept", ((Map<String, Object>) props.get("dotted")).get("key"));
        assertEquals("one two", props.get("multi"));
    }

    @Test
    void lenientOnRedefinedKeysButRejectsGarbage() throws Exception {
        assertEquals("b", Toml.parse("x = \"a\"\nx = \"b\"\n").get("x"));
        assertThrows(Toml.TomlException.class, () -> Toml.parse("x = \"unterminated\n"));
        assertThrows(Toml.TomlException.class, () -> Toml.parse("[[broken"));
    }

    @Test
    void writerOutputParsesBack() throws Exception {
        TomlWriter w = new TomlWriter().kv("a", "quote \" and \\ back").kv("n", 3L).kv("list", List.of("x", "y"))
                .arrayTable("mods").kv("modId", "m").kv("description", "line1\nline2\n");
        Map<String, Object> t = Toml.parse(w.toString());
        assertEquals("quote \" and \\ back", t.get("a"));
        assertEquals(3L, t.get("n"));
        assertEquals(List.of("x", "y"), t.get("list"));
        assertTrue(t.get("mods") instanceof List<?>);
    }
}
