package neotinkers.bridge.translator;

import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.verify.ClassSource;
import neotinkers.bridge.translator.verify.TargetClasspath;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JarTranslatorTest {
    @Test
    void producesALoadableNeoForgeLayout() throws Exception {
        JarModel jar = JarModel.fromBytes("addon.jar", TestJars.entries()
                .put("META-INF/mods.toml", TestJars.MODS_TOML)
                .put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n")
                .put("META-INF/SIGNER.SF", "x")
                .cls(RemapTest.addonClass())
                .put("data/testaddon/recipes/a.json", "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"tag\":\"forge:ores/tin\"},\"result\":\"x:b\"}")
                .put("assets/testaddon/lang/en_us.json", "{}")
                .zip());
        try (TargetClasspath t = TargetClasspath.builder().addSource(ClassSource.memory("empty", Map.of()), TargetClasspath.Role.MINECRAFT).build()) {
            AddonChecker checker = new AddonChecker(RemapTest.TABLE, t, TargetVersions.of("1.0", "2.0"));
            JarTranslator.TranslatedJar out = checker.translate(jar);
            Set<String> names = out.entries().keySet();
            assertTrue(names.contains("META-INF/neoforge.mods.toml"));
            assertFalse(names.contains("META-INF/mods.toml"));
            assertFalse(names.contains("META-INF/SIGNER.SF"));
            assertTrue(names.contains("data/testaddon/recipe/a.json"));
            assertTrue(names.contains("assets/testaddon/lang/en_us.json"));
            String recipe = new String(out.entries().get("data/testaddon/recipe/a.json"));
            assertTrue(recipe.contains("\"c:ores/tin\"") && recipe.contains("\"id\": \"x:b\""), recipe);
            ClassNode n = new ClassNode();
            new ClassReader(out.entries().get("com/example/MyItem.class")).accept(n, 0);
            assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("appendHoverText")));
            byte[] zip = out.toZip();
            assertEquals(out.entries().size(), JarModel.fromBytes("t.jar", zip).entries().size());
        }
    }
}
