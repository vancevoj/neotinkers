package neotinkers.bridge.engine;

import neotinkers.bridge.shell.ShellConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardTest {
    static Path translated(Path dir, String name, String... classes) throws IOException {
        Path p = dir.resolve(name);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(p))) {
            z.putNextEntry(new ZipEntry("META-INF/neoforge.mods.toml"));
            z.write("x".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            for (String c : classes) {
                z.putNextEntry(new ZipEntry(c));
                z.closeEntry();
            }
        }
        return p;
    }

    static CrashGuard.Index index(Path dir) throws IOException {
        CrashGuard.Addon bad = new CrashGuard.Addon("k1", "BadAddon-1.0.jar", "Bad Addon", List.of("badaddon"),
                translated(dir, "BadAddon-bridge-1.jar", "com/bad/BadAddon.class", "com/bad/Ticker.class", "badaddon.mixins.json"));
        CrashGuard.Addon good = new CrashGuard.Addon("k2", "Good-1.0.jar", "Good", List.of("good"),
                translated(dir, "Good-bridge-2.jar", "org/good/Good.class"));
        return CrashGuard.Index.of(List.of(bad, good), new ArrayList<>());
    }

    static final String REPORT = """
            ---- Minecraft Crash Report ----
            // Daisy, daisy...

            Time: 2026-11-30 12:00:00
            Description: Exception in server tick loop

            java.lang.IllegalStateException: boom on tick 200
            \tat TRANSFORMER/badaddon@1.0/com.bad.Ticker.onTick(Ticker.java:12) ~[BadAddon-bridge-1.jar%23200!/:1.0]
            \tat TRANSFORMER/org.good@1.0/org.good.Good.relay(Good.java:3) ~[Good-bridge-2.jar%23201!/:1.0]
            \tat MC-BOOTSTRAP/net.neoforged.bus/net.neoforged.bus.EventBus.post(EventBus.java:360) ~[bus-8.0.2.jar%2391!/:?]
            \tat TRANSFORMER/minecraft@1.21.1/net.minecraft.server.MinecraftServer.tickServer(MinecraftServer.java:900) ~[server-1.21.1.jar%23192!/:?]


            A detailed walkthrough of the error, its code path and all known details is as follows:
            ---------------------------------------------------------------------------------------

            -- Head --
            \tat TRANSFORMER/org.good@1.0/org.good.Good.relay(Good.java:3)
            """;

    @Test
    void crashReportBlamesTopmostAddonFrame(@TempDir Path dir) throws IOException {
        List<CrashGuard.Blame> b = CrashGuard.blame(new CrashGuard.Evidence(REPORT, "crash-reports/c.txt", false), index(dir));
        assertEquals(1, b.size());
        assertEquals("k1", b.get(0).addon().key());
        assertTrue(b.get(0).why().contains("IllegalStateException: boom on tick 200 in Ticker.onTick"), b.get(0).why());
    }

    @Test
    void crashWithoutAddonCodeBlamesNobody(@TempDir Path dir) throws IOException {
        String vanilla = """
                Description: Ticking entity

                java.lang.NullPointerException: Cannot invoke "Object.toString()"
                \tat TRANSFORMER/tconstruct@1.21.1/slimeknights.tconstruct.Foo.bar(Foo.java:1)
                \tat TRANSFORMER/minecraft@1.21.1/net.minecraft.world.entity.Entity.tick(Entity.java:2)
                """;
        assertTrue(CrashGuard.blame(new CrashGuard.Evidence(vanilla, "c", false), index(dir)).isEmpty());
    }

    @Test
    void deepestCauseWins(@TempDir Path dir) throws IOException {
        String text = """
                java.lang.RuntimeException: wrapper
                \tat org.good.Good.relay(Good.java:3)
                Caused by: java.lang.ArithmeticException: / by zero
                \tat net.minecraft.Util.x(Util.java:1)
                \tat com.bad.BadAddon$1.run(BadAddon.java:9)
                \t... 4 more
                """;
        List<CrashGuard.Blame> b = CrashGuard.blame(new CrashGuard.Evidence(text, "c", false), index(dir));
        assertEquals("k1", b.get(0).addon().key());
        assertTrue(b.get(0).why().contains("ArithmeticException"), b.get(0).why());
    }

    @Test
    void mixinFailureBlamedByMessage(@TempDir Path dir) throws IOException {
        String text = """
                java.lang.RuntimeException: Mixin transformation of net.minecraft.world.entity.player.Player failed
                \tat org.spongepowered.asm.Foo.bar(Foo.java:1)
                Caused by: org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException: Critical injection failure: @Inject annotation on onJump could not find any targets matching 'jumpFromGround' in net/minecraft/world/entity/player/Player. Using refmap badaddon.refmap.json [PREINJECT Applicator Phase -> badaddon.mixins.json:PlayerMixin from mod badaddon -> Prepare Injections]
                \tat org.spongepowered.asm.mixin.injection.struct.InjectionInfo.validateTargets(InjectionInfo.java:656)
                """;
        List<CrashGuard.Blame> b = CrashGuard.blame(new CrashGuard.Evidence(text, "c", false), index(dir));
        assertEquals("k1", b.get(0).addon().key());
    }

    @Test
    void loadingErrorsBlameTheNamedMod(@TempDir Path dir) throws IOException {
        StringBuilder dump = new StringBuilder();
        dump.append(CrashGuard.issueBlock("fml.modloadingissue.failedtoloadmod", List.of("x"), "badaddon", null,
                new IllegalArgumentException("bad constructor")));
        dump.append(CrashGuard.issueBlock("fml.modloadingissue.failedtoloadmod", List.of("y"), "somethingelse", null,
                new IllegalStateException("not ours")));
        List<CrashGuard.Blame> b = CrashGuard.blame(new CrashGuard.Evidence(dump.toString(), "the loading errors", true), index(dir));
        assertEquals(1, b.size());
        assertEquals("k1", b.get(0).addon().key());
    }

    @Test
    void reviewQuarantinesAndConsumesTheJournal(@TempDir Path game) throws IOException {
        Path cache = game.resolve(".cache/legacybridge");
        Files.createDirectories(cache);
        Path jar = translated(cache, "BadAddon-bridge-1.jar", "com/bad/Ticker.class");
        CrashGuard g = new CrashGuard(cache, game);
        long launch = System.currentTimeMillis() - 60_000;
        g.writeJournal(launch, List.of(new CrashGuard.Addon("abc123", "BadAddon-1.0.jar", "Bad Addon", List.of("badaddon"), jar)));
        Path reports = Files.createDirectories(game.resolve("crash-reports"));
        Path old = Files.writeString(reports.resolve("crash-old-server.txt"), REPORT);
        Files.setLastModifiedTime(old, FileTime.fromMillis(launch - 3_600_000));
        List<String> log = new ArrayList<>();
        assertTrue(g.review(log).isEmpty(), "a crash report older than the launch is not evidence");

        g.writeJournal(launch, List.of(new CrashGuard.Addon("abc123", "BadAddon-1.0.jar", "Bad Addon", List.of("badaddon"), jar)));
        Files.writeString(reports.resolve("crash-new-server.txt"), REPORT);
        List<CrashGuard.Blame> blamed = g.review(log);
        assertEquals(1, blamed.size(), String.join("\n", log));
        assertFalse(Files.exists(g.journalFile()));
        Map<String, String> reasons = g.reasons();
        assertTrue(reasons.get("abc123").startsWith("it crashed the game on "), reasons.toString());
        assertTrue(reasons.get("abc123").contains("crash-reports/crash-new-server.txt"));
        assertEquals(Set.of("badaddon"), g.quarantinedIds());
        assertTrue(g.review(log).isEmpty(), "the same crash is never read twice");
    }

    @Test
    void quarantinedAddonIsSkippedAndOthersLoad(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        Path a = BridgeCoreTest.dataAddon(mods, "a.jar", "addona");
        Path b = BridgeCoreTest.dataAddon(mods, "b.jar", "addonb", "addona");
        Path c = BridgeCoreTest.dataAddon(mods, "c.jar", "addonc");
        BridgeCache cache = new BridgeCache(dir);
        BridgeCore.Outcome first = new BridgeCore().run(new BridgeCore.Input(List.of(a, b, c), ShellConfig.defaults(), BridgeCoreTest.NATIVE,
                cache, true, "t"));
        String keyA = first.decisions().get(0).key();
        assertNotNull(keyA);
        BridgeCore.Outcome second = new BridgeCore().run(new BridgeCore.Input(List.of(a, b, c), ShellConfig.defaults(), BridgeCoreTest.NATIVE,
                cache, true, "t", null, null, null, List.of(), List.of(), Map.of(keyA, CrashGuard.reason("2026-11-30 12:00", "x", ""))));
        Map<String, BridgeCore.Decision> byFile = new LinkedHashMap<>();
        second.decisions().forEach(d -> byFile.put(d.fileName(), d));
        assertFalse(byFile.get("a.jar").loaded());
        assertTrue(byFile.get("a.jar").reason().startsWith("it crashed the game"));
        assertFalse(byFile.get("b.jar").loaded(), "an addon that needs a switched off addon stays off too");
        assertTrue(byFile.get("c.jar").loaded());
    }

    @Test
    void brokenJarOnlySkipsItself(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        Path broken = Files.write(mods.resolve("broken.jar"), new byte[]{'P', 'K', 3, 4, 1, 2, 3});
        Path c = BridgeCoreTest.dataAddon(mods, "c.jar", "addonc");
        BridgeCore.Outcome out = new BridgeCore().run(new BridgeCore.Input(List.of(broken, c), ShellConfig.defaults(), BridgeCoreTest.NATIVE,
                new BridgeCache(dir), true, "t"));
        assertFalse(out.decisions().get(0).loaded());
        assertTrue(out.decisions().get(1).loaded());
    }

    @Test
    void clientWarningScreenShowsOncePerChange(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        Path a = BridgeCoreTest.dataAddon(mods, "a.jar", "addona");
        Path b = BridgeCoreTest.dataAddon(mods, "b.jar", "addonb");
        BridgeCache cache = new BridgeCache(dir);
        java.util.function.Function<List<Path>, Boolean> launch = jars -> {
            try {
                return new BridgeCore().run(new BridgeCore.Input(jars, ShellConfig.defaults(), BridgeCoreTest.NATIVE, cache, false, "t")).warningsAsIssues();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        };
        assertTrue(launch.apply(List.of(a, b)), "first launch shows the screen");
        assertFalse(launch.apply(List.of(a, b)), "nothing changed");
        assertTrue(launch.apply(List.of(a)), "b is gone: the screen says so");
        assertFalse(launch.apply(List.of(a)), "and only once");
    }

    // ---- world guard ----

    static void levelDat(Path world, String... modIds) throws IOException {
        Files.createDirectories(world);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(new GZIPOutputStream(bos))) {
            o.writeByte(10);
            o.writeUTF("");
            o.writeByte(10);
            o.writeUTF("fml");
            o.writeByte(9);
            o.writeUTF("LoadingModList");
            o.writeByte(10);
            o.writeInt(modIds.length);
            for (String id : modIds) {
                o.writeByte(8);
                o.writeUTF("ModId");
                o.writeUTF(id);
                o.writeByte(8);
                o.writeUTF("ModVersion");
                o.writeUTF("1.0");
                o.writeByte(0);
            }
            o.writeByte(0);
            o.writeByte(10);
            o.writeUTF("Data");
            o.writeByte(4);
            o.writeUTF("Time");
            o.writeLong(5);
            o.writeByte(12);
            o.writeUTF("longs");
            o.writeInt(2);
            o.writeLong(1);
            o.writeLong(2);
            o.writeByte(0);
            o.writeByte(0);
        }
        Files.write(world.resolve("level.dat"), bos.toByteArray());
    }

    @Test
    void readsTheModListOfARealWorld() throws IOException {
        Path real = Path.of("/ai/work/tinkers/_media/client/saves/scene121/level.dat");
        if (Files.isRegularFile(real)) {
            assertEquals(Set.of("minecraft", "neoforge", "tconstruct", "mantle"), WorldGuard.savedMods(real));
        }
    }

    @Test
    void backsUpOnlyWorldsThatLoseAddonContentAndOnlyOnce(@TempDir Path game) throws IOException {
        levelDat(game.resolve("saves/With Addon"), "minecraft", "tconstruct", "badaddon");
        levelDat(game.resolve("saves/Plain"), "minecraft", "tconstruct");
        Files.writeString(game.resolve("saves/With Addon/region.mca"), "chunks");
        Files.writeString(game.resolve("saves/With Addon/session.lock"), "locked");
        Path cache = Files.createDirectories(game.resolve(".cache/legacybridge"));
        List<String> log = new ArrayList<>();
        List<String> w = WorldGuard.run(game, false, Set.of("badaddon"), Set.of("minecraft", "tconstruct"), Map.of("badaddon", "Bad Addon"), cache, log);
        assertEquals(1, w.size(), String.join("\n", log));
        assertTrue(w.get(0).contains("With Addon") && w.get(0).contains("Bad Addon"), w.get(0));
        Path zip;
        try (var s = Files.list(game.resolve("backups/neotinkers-bridge"))) {
            zip = s.findFirst().orElseThrow();
        }
        try (ZipFile z = new ZipFile(zip.toFile())) {
            assertNotNull(z.getEntry("With Addon/region.mca"));
            assertNotNull(z.getEntry("With Addon/level.dat"));
            assertNull(z.getEntry("With Addon/session.lock"));
        }
        assertTrue(WorldGuard.run(game, false, Set.of("badaddon"), Set.of("minecraft", "tconstruct"), Map.of(), cache, log).isEmpty(),
                "the same state of a world is backed up once");
        assertTrue(WorldGuard.run(game, false, Set.of("badaddon"), Set.of("minecraft", "tconstruct", "badaddon"), Map.of(), cache, log).isEmpty(),
                "nothing to back up while the addon loads");
    }

    @Test
    void dedicatedServerUsesLevelName(@TempDir Path game) throws IOException {
        Files.writeString(game.resolve("server.properties"), "level-name=myworld\n");
        levelDat(game.resolve("myworld"), "badaddon");
        assertEquals(List.of(game.resolve("myworld")), WorldGuard.worlds(game, true));
    }
}
