package neotinkers.bridge.translator;

import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.meta.MetadataTranslator;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.toml.Toml;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetadataTest {
    @Test
    @SuppressWarnings("unchecked")
    void synthesizesNeoForgeModsToml() throws Exception {
        JarModel jar = JarModel.fromBytes("addon.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML)
                .put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMixinConfigs: testaddon.mixins.json\nImplementation-Version: 1.2\n")
                .put("testaddon.mixins.json", "{\"package\":\"com.example.mixin\",\"mixins\":[]}")
                .put("META-INF/accesstransformer.cfg", "public net.minecraft.world.item.ItemStack f_41583_\n")
                .zip());
        MetadataTranslator.Result r = new MetadataTranslator().translate(jar, TargetVersions.of("1.21.1-3.12.1-v1.33-dev", "1.21.1-1.21.0-v1.28"));
        Map<String, Object> t = Toml.parse(r.toml());
        assertEquals("javafml", t.get("modLoader"));
        assertEquals("[4,)", t.get("loaderVersion"));
        assertEquals("MIT", t.get("license"));
        assertEquals(jar.sha256(), t.get("bridgeSourceSha256"));
        Map<String, Object> mod = ((List<Map<String, Object>>) t.get("mods")).get(0);
        assertEquals("testaddon", mod.get("modId"));
        assertFalse(mod.containsKey("displayTest"));
        assertEquals("testaddon.mixins.json", ((List<Map<String, Object>>) t.get("mixins")).get(0).get("config"));
        assertEquals("META-INF/accesstransformer.cfg", ((List<Map<String, Object>>) t.get("accessTransformers")).get(0).get("file"));
        List<Map<String, Object>> deps = (List<Map<String, Object>>) ((Map<String, Object>) t.get("dependencies")).get("testaddon");
        assertEquals(3, deps.size(), "forge dependency dropped");
        Map<String, String> ranges = new java.util.HashMap<>();
        Map<String, String> types = new java.util.HashMap<>();
        for (Map<String, Object> d : deps) {
            ranges.put((String) d.get("modId"), (String) d.get("versionRange"));
            types.put((String) d.get("modId"), (String) d.get("type"));
        }
        assertEquals("[1.21.1]", ranges.get("minecraft"));
        assertEquals("[1.21.1-3.12.1-v1.33-dev]", ranges.get("tconstruct"));
        assertEquals("*", ranges.get("jei"), "1.20.1 version numbers of other mods do not apply to their 1.21.1 builds");
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("jei [15.2,16) accepts any version")), r.notes().toString());
        assertEquals("required", types.get("tconstruct"));
        assertEquals("optional", types.get("jei"));
        for (Map<String, Object> d : deps) {
            if (d.get("modId").equals("tconstruct")) {
                assertEquals("AFTER", d.get("ordering"), "addon data loads after Neo Tinkers' so its replacements apply");
            }
        }
        Map<String, Object> props = (Map<String, Object>) ((Map<String, Object>) t.get("modproperties")).get("testaddon");
        assertEquals(jar.sha256(), props.get(MetadataTranslator.SOURCE_SHA256_PROPERTY));
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("forge")));
    }

    @Test
    void libraryJarsHaveNoMetadata() throws Exception {
        JarModel jar = JarModel.fromBytes("lib.jar", TestJars.entries().put("a/B.txt", "x").zip());
        MetadataTranslator.Result r = new MetadataTranslator().translate(jar, TargetVersions.of("x", "y"));
        assertNull(r.toml());
        assertEquals(List.of("no mods.toml (library jar)"), r.notes());
    }

    @Test
    @SuppressWarnings("unchecked")
    void addonsWithoutTinkersDependencyLoadAfterIt() throws Exception {
        JarModel jar = JarModel.fromBytes("delight.jar", TestJars.entries()
                .put("META-INF/mods.toml", "modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"td\"\nversion=\"1\"\n"
                        + "[[dependencies.td]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"[1.20.1,1.21)\"\nordering=\"NONE\"\nside=\"BOTH\"\n")
                .zip());
        Map<String, Object> t = Toml.parse(new MetadataTranslator().translate(jar, TargetVersions.of("1.21.1-3.12.1-v1.33-dev", "1.21.1-1.21.0-v1.28")).toml());
        List<Map<String, Object>> deps = (List<Map<String, Object>>) ((Map<String, Object>) t.get("dependencies")).get("td");
        Map<String, Object> tc = deps.stream().filter(d -> d.get("modId").equals("tconstruct")).findFirst().orElseThrow();
        assertEquals("optional", tc.get("type"));
        assertEquals("AFTER", tc.get("ordering"));
    }
}
