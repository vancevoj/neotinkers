package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellConfig;
import neotinkers.bridge.translator.toml.Toml;
import neotinkers.bridge.translator.util.Hashing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeCoreTest {
    static final Map<String, String> NATIVE = Map.of("minecraft", "1.21.1", "neoforge", "21.1.266",
            "tconstruct", "1.21.1-3.12.1-v1.33-dev", "mantle", "1.21.1-1.21.0-v1.28", "jei", "19.21.0");

    static String toml(String id, String name, String... requiredDeps) {
        StringBuilder sb = new StringBuilder("modLoader=\"lowcodefml\"\nloaderVersion=\"[47,)\"\nlicense=\"MIT\"\n[[mods]]\n    modId=\"" + id
                + "\"\n    version=\"1.0.0\"\n    displayName=\"" + name + "\"\n    description='''\n    A test addon.\n    '''\n"
                + "[[dependencies." + id + "]]\n    modId=\"tconstruct\"\n    mandatory=true\n    versionRange=\"[3.10,)\"\n    ordering=\"AFTER\"\n    side=\"BOTH\"\n");
        for (String d : requiredDeps) {
            sb.append("[[dependencies.").append(id).append("]]\n    modId=\"").append(d).append("\"\n    mandatory=true\n    versionRange=\"*\"\n    ordering=\"NONE\"\n    side=\"BOTH\"\n");
        }
        return sb.toString();
    }

    static Path jar(Path dir, String name, Map<String, String> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        Path p = dir.resolve(name);
        Files.write(p, bos.toByteArray());
        return p;
    }

    static Path dataAddon(Path mods, String file, String id, String... deps) throws IOException {
        Map<String, String> e = new LinkedHashMap<>();
        e.put("META-INF/mods.toml", toml(id, "Addon " + id, deps));
        e.put("pack.mcmeta", "{\"pack\":{\"description\":\"old pack\",\"pack_format\":15}}");
        e.put("data/" + id + "/recipes/a.json", "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"tag\":\"forge:ingots/tin\"},\"result\":\"" + id + ":b\"}");
        e.put("data/" + id + "/recipes/nbt.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"type\":\"forge:partial_nbt\",\"item\":\"x:a\",\"nbt\":{}}],\"result\":{\"item\":\"x:b\"}}");
        e.put("assets/" + id + "/lang/en_us.json", "{}");
        return jar(mods, file, e);
    }

    static BridgeCore.Input input(List<Path> claimed, ShellConfig config, Path game, boolean server, Map<String, String> nativeMods) {
        return new BridgeCore.Input(claimed, config, nativeMods, new BridgeCache(game), server, "shell-1");
    }

    @Test
    void translatesDataAddonsAndReusesTheCache(@TempDir Path game) throws Exception {
        Path mods = Files.createDirectories(game.resolve("mods"));
        Path wood = dataAddon(mods, "Wood.jar", "wood");
        BridgeCore.Outcome first = new BridgeCore().run(input(List.of(wood), ShellConfig.defaults(), game, false, NATIVE));
        BridgeCore.Decision d = first.decisions().get(0);
        assertTrue(d.loaded(), String.valueOf(d.reason()));
        assertFalse(d.cacheHit());
        assertTrue(d.translated().startsWith(game.resolve(".cache/legacybridge/addons")));
        try (ZipFile z = new ZipFile(d.translated().toFile())) {
            assertNull(z.getEntry("META-INF/mods.toml"));
            Map<String, Object> neo = Toml.parse(new String(z.getInputStream(z.getEntry("META-INF/neoforge.mods.toml")).readAllBytes(), StandardCharsets.UTF_8));
            assertEquals("lowcodefml", neo.get("modLoader"));
            String desc = String.valueOf(((Map<?, ?>) ((List<?>) neo.get("mods")).get(0)).get("description"));
            assertTrue(desc.contains("Loaded through the Neo Tinkers' addon bridge"), desc);
            String pack = new String(z.getInputStream(z.getEntry("pack.mcmeta")).readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(pack.contains("pack_format"), pack);
            assertTrue(pack.contains("old pack"));
            assertTrue(new String(z.getInputStream(z.getEntry("data/wood/recipe/a.json")).readAllBytes(), StandardCharsets.UTF_8).contains("c:ingots/tin"));
            assertNull(z.getEntry("data/wood/recipe/nbt.json"), "untranslatable files are dropped");
        }
        String report = Files.readString(d.report());
        assertTrue(report.contains("data/wood/recipes/nbt.json") && report.contains("partial NBT"), report);
        assertEquals(1, first.warnings().size(), "running addons get the one general warning");
        assertTrue(first.warnings().get(0).contains("compatibility layer") && first.warnings().get(0).contains("Addon wood"), first.warnings().toString());

        byte[] cached = Files.readAllBytes(d.translated());
        BridgeCore.Outcome second = new BridgeCore().run(input(List.of(wood), ShellConfig.defaults(), game, false, NATIVE));
        assertTrue(second.decisions().get(0).cacheHit());
        assertEquals(d.translated(), second.decisions().get(0).translated());
        assertTrue(java.util.Arrays.equals(cached, Files.readAllBytes(d.translated())));

        Map<String, String> newer = new LinkedHashMap<>(NATIVE);
        newer.put("tconstruct", "1.21.1-3.12.1-v1.34");
        BridgeCore.Outcome third = new BridgeCore().run(input(List.of(wood), ShellConfig.defaults(), game, false, newer));
        assertNotEquals(d.translated(), third.decisions().get(0).translated(), "a new Neo Tinkers' version gives a new cache key");
        assertFalse(third.decisions().get(0).cacheHit());
        assertNotEquals(BridgeCache.key("a", "f", "v1"), BridgeCache.key("a", "f", "v2"));
    }

    @Test
    void translatesNestedLegacyAddons(@TempDir Path game) throws Exception {
        Path mods = Files.createDirectories(game.resolve("mods"));
        Path build = Files.createDirectories(game.resolve("build"));
        Path inner = dataAddon(build, "inner-1.0.jar", "inner");
        Path bundledJei = dataAddon(build, "jei-old.jar", "jei");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            z.write(toml("outer", "Outer").getBytes(StandardCharsets.UTF_8));
            z.putNextEntry(new ZipEntry("META-INF/jarjar/inner-1.0.jar"));
            z.write(Files.readAllBytes(inner));
            z.putNextEntry(new ZipEntry("META-INF/jarjar/jei-old.jar"));
            z.write(Files.readAllBytes(bundledJei));
            z.putNextEntry(new ZipEntry("data/outer/recipes/a.json"));
            z.write("{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"x:a\"},\"result\":\"x:b\"}".getBytes(StandardCharsets.UTF_8));
        }
        Path outer = Files.write(mods.resolve("Outer.jar"), bos.toByteArray());
        BridgeCore.Outcome out = new BridgeCore().run(input(List.of(outer), ShellConfig.defaults(), game, false, NATIVE));
        Map<String, BridgeCore.Decision> byFile = new LinkedHashMap<>();
        out.decisions().forEach(d -> byFile.put(d.fileName(), d));
        assertTrue(byFile.get("Outer.jar").loaded(), String.valueOf(byFile.get("Outer.jar").reason()));
        assertTrue(byFile.containsKey("inner-1.0.jar"), "a nested legacy addon is translated on its own: " + byFile.keySet());
        assertTrue(byFile.get("inner-1.0.jar").loaded(), String.valueOf(byFile.get("inner-1.0.jar").reason()));
        assertFalse(byFile.containsKey("jei-old.jar"), "a nested mod installed natively is left out");
        assertTrue(out.log().stream().anyMatch(l -> l.contains("jei-old.jar") && l.contains("the installed NeoForge jei is used")), out.log().toString());
        assertEquals(2, out.loaded().size());
    }

    @Test
    void skipsWithPlainReasons(@TempDir Path game) throws Exception {
        Path mods = Files.createDirectories(game.resolve("mods"));
        Path code = jar(mods, "Code.jar", Map.of("META-INF/mods.toml", toml("codey", "Codey"), "a/B.class", "not really a class"));
        Path needsCode = dataAddon(mods, "NeedsCode.jar", "needs_codey", "codey");
        Path needsMissing = dataAddon(mods, "NeedsCreate.jar", "needs_create", "create");
        Path needsJei = dataAddon(mods, "NeedsJei.jar", "needs_jei", "jei");
        Path off = dataAddon(mods, "Off.jar", "offmod");
        Path dup = dataAddon(mods, "Dup.jar", "jei");
        Path twin = dataAddon(mods, "Twin.jar", "needs_jei");
        ShellConfig config = ShellConfig.parse("disabled = [\"offmod\"]\n");
        BridgeCore.Outcome out = new BridgeCore().run(input(List.of(code, needsCode, needsMissing, needsJei, off, dup, twin), config, game, true,
                NATIVE));
        Map<String, String> reasons = new LinkedHashMap<>();
        out.decisions().forEach(d -> reasons.put(d.fileName(), d.reason()));
        assertEquals(Messages.CONTAINS_CODE, reasons.get("Code.jar"));
        assertTrue(reasons.get("NeedsCode.jar").startsWith("it depends on Codey (codey), which was not loaded"), reasons.get("NeedsCode.jar"));
        assertEquals("it needs Create (create) for Minecraft 1.21.1, which is not installed", reasons.get("NeedsCreate.jar"));
        assertNull(reasons.get("NeedsJei.jar"), "a required mod that is installed natively is fine");
        assertTrue(reasons.get("Off.jar").contains("switched off in config/neotinkers-bridge.toml"));
        assertEquals("a NeoForge version of jei is already installed", reasons.get("Dup.jar"));
        assertTrue(reasons.get("Twin.jar").startsWith("another legacy jar already provides needs_jei"), reasons.get("Twin.jar"));
        assertEquals(1, out.loaded().size());
        assertTrue(out.warningsAsIssues(), "a dedicated server reports warnings every start");
        assertTrue(out.warnings().stream().anyMatch(w -> w.contains("Not loaded: Codey (Code.jar) cannot run with Neo Tinkers") && w.contains("it contains code")), out.warnings().toString());
        assertTrue(out.warnings().get(0).contains("running a Forge 1.20.1 Tinkers addon"), "the general warning comes first");
        assertTrue(out.warnings().stream().noneMatch(w -> w.contains("'")), "no ASCII apostrophes in FML message patterns");

        ShellConfig oldFile = ShellConfig.parse("mode = \"verified_only\"\n");
        assertNull(oldFile.problem(), "the mode setting of older builds is ignored");
        BridgeCore.Outcome all = new BridgeCore().run(input(List.of(needsJei), oldFile, game, true, NATIVE));
        assertTrue(all.decisions().get(0).loaded(), "there is no verified list: every addon that can run loads");
    }

    @Test
    void clientWarningsOnlyWhenTheSetChanges(@TempDir Path game) throws Exception {
        Path mods = Files.createDirectories(game.resolve("mods"));
        Path a = dataAddon(mods, "A.jar", "mod_a");
        Path b = dataAddon(mods, "B.jar", "mod_b");
        BridgeCore core = new BridgeCore();
        assertTrue(core.run(input(List.of(a, b), ShellConfig.defaults(), game, false, NATIVE)).warningsAsIssues());
        BridgeCore.Outcome same = core.run(input(List.of(a, b), ShellConfig.defaults(), game, false, NATIVE));
        assertFalse(same.warningsAsIssues(), "unchanged set: no client screen");
        assertEquals(1, same.warnings().size(), "but still logged, as one general warning");
        assertTrue(core.run(input(List.of(a, b), ShellConfig.defaults(), game, true, NATIVE)).warningsAsIssues(),
                "a dedicated server reports every start");
        BridgeCore.Outcome removed = core.run(input(List.of(a), ShellConfig.defaults(), game, false, NATIVE));
        assertTrue(removed.warningsAsIssues());
        assertTrue(removed.warnings().stream().anyMatch(w -> w.contains("Addon mod_b (mod_b) was loaded through the addon bridge last time")
                && w.contains("disappear")), removed.warnings().toString());
        assertFalse(core.run(input(List.of(a), ShellConfig.defaults(), game, false, NATIVE)).warnings().stream()
                .anyMatch(w -> w.contains("last time")), "the switched off warning appears once");
    }

}
