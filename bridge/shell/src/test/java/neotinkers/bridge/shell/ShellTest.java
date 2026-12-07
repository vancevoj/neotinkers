package neotinkers.bridge.shell;

import cpw.mods.jarhandling.JarContents;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShellTest {
    static final String ADDON_TOML = """
            modLoader="lowcodefml"
            loaderVersion="[47,)"
            license="MIT"
            [[mods]]
                modId="tinkers_wood"
                description='''
                Re-adds wood. [[dependencies.fake]] modId="tconstruct" is only text here.
                '''
            [[dependencies.tinkers_wood]]
                modId="tconstruct" # the real dependency
                mandatory=true
                versionRange="[3.10.0,)"
            """;

    static byte[] zip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    @Test
    void claimFilterReadsModsTomlLikeAPerson() {
        assertTrue(ClaimScanner.isLegacyTinkersAddon(ADDON_TOML));
        assertTrue(ClaimScanner.isLegacyTinkersAddon("[[mods]]\nmodId = 'x'\n[[dependencies.x]]\nmodId = 'mantle'\nmandatory = false\n"));
        assertFalse(ClaimScanner.isLegacyTinkersAddon("[[mods]]\nmodId=\"tconstruct\"\n[[dependencies.tconstruct]]\nmodId=\"mantle\"\n"),
                "the old Tinkers jar itself is not an addon");
        assertFalse(ClaimScanner.isLegacyTinkersAddon("[[mods]]\nmodId=\"rackitup\"\n[[dependencies.rackitup]]\nmodId=\"forge\"\n"));
        assertFalse(ClaimScanner.isLegacyTinkersAddon("[[mods]]\nmodId=\"x\" # depends on modId=\"tconstruct\" one day\n"));
        assertFalse(ClaimScanner.isLegacyTinkersAddon("""
                [[mods]]
                modId="x"
                description='''
                [[dependencies.x]]
                modId="tconstruct"
                '''
                """), "text inside a multi-line description is not a dependency");
    }

    @Test
    void claimScanMirrorsTheModsFolderLocator(@TempDir Path mods) throws IOException {
        Files.write(mods.resolve("b-addon.JAR"), zip(Map.of("META-INF/mods.toml", ADDON_TOML)));
        Files.write(mods.resolve("A-addon.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML)));
        Files.write(mods.resolve("universal-old.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML, "META-INF/neoforge.mods.toml", "x",
                "data/x/recipes/a.json", "{}")));
        Files.write(mods.resolve("universal-new.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML, "META-INF/neoforge.mods.toml", "x",
                "data/x/recipe/a.json", "{}")));
        Files.write(mods.resolve("universal-both.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML, "META-INF/neoforge.mods.toml", "x",
                "data/x/recipes/a.json", "{}", "data/x/recipe/a.json", "{}")));
        Files.write(mods.resolve("universal-code.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML, "META-INF/neoforge.mods.toml", "x",
                "data/x/recipes/a.json", "{}", "x/Mod.class", "")));
        Files.write(mods.resolve("other-forge.jar"), zip(Map.of("META-INF/mods.toml", "[[mods]]\nmodId=\"o\"\n[[dependencies.o]]\nmodId=\"forge\"\n")));
        // named for Tinkers with Tinkers IDs in its data, but no declared dependency (Tinkers' Delight): claimed
        Files.write(mods.resolve("named-tinkers.jar"), zip(Map.of("META-INF/mods.toml", "[[mods]]\nmodId=\"td\"\ndisplayName=\"Tinkers' Delight\"\n",
                "data/td/recipes/a.json", "{\"result\": \"tconstruct:cheese\"}")));
        // Tinkers IDs in its data but not named for Tinkers (a big mod with compat recipes): left alone
        Files.write(mods.resolve("compat-forge.jar"), zip(Map.of("META-INF/mods.toml", "[[mods]]\nmodId=\"big\"\ndisplayName=\"Big Mod\"\n",
                "data/big/recipes/a.json", "{\"result\": \"tconstruct:cheese\"}")));
        Files.write(mods.resolve("located.jar"), zip(Map.of("META-INF/mods.toml", ADDON_TOML)));
        Files.write(mods.resolve("broken.jar"), "not a zip".getBytes(StandardCharsets.UTF_8));
        Files.write(mods.resolve("readme.txt"), zip(Map.of("META-INF/mods.toml", ADDON_TOML)));
        Files.createDirectory(mods.resolve("dir.jar"));
        List<Path> claimed = ClaimScanner.scan(mods, p -> p.getFileName().toString().equals("located.jar"));
        assertEquals(List.of("A-addon.jar", "b-addon.JAR", "named-tinkers.jar", "universal-old.jar"), claimed.stream().map(p -> p.getFileName().toString()).toList());
        assertTrue(ClaimScanner.scan(mods.resolve("missing"), p -> false).isEmpty());
    }

    @Test
    void configDefaultsParsingAndKillSwitch(@TempDir Path dir) throws IOException {
        ShellConfig created = ShellConfig.load(dir);
        assertEquals(ShellConfig.defaults(), created);
        assertTrue(Files.readString(dir.resolve(ShellConfig.FILE_NAME)).contains("enabled = true"));
        assertEquals(ShellConfig.defaults(), ShellConfig.parse(ShellConfig.defaultText()));
        ShellConfig c = ShellConfig.parse("enabled = false\nmode = \"verified_only\"\ndisabled = [\"Some.JAR\", \"tinkers_wood\"]\n");
        assertFalse(c.enabled());
        assertTrue(c.isDisabled("some.jar", List.of()));
        assertTrue(c.isDisabled("x.jar", List.of("TINKERS_WOOD")));
        assertFalse(c.isDisabled("x.jar", List.of("other")));
        assertNull(c.problem());
        ShellConfig bad = ShellConfig.parse("mode = \"sometimes\"\nenabled = \"yes\"\n");
        assertTrue(bad.enabled());
        assertNotNull(bad.problem());
        assertNotNull(ShellConfig.parse("enabled = = true").problem());
        // files from older builds have no guard settings: both default to on
        ShellConfig old = ShellConfig.parse("enabled = true\ndisabled = []\ncode_addons = \"strict\"\n");
        assertTrue(old.crashGuard() && old.backupWorlds() && old.problem() == null);
        ShellConfig off = ShellConfig.parse("crash_guard = false\nbackup_worlds = false\n");
        assertTrue(!off.crashGuard() && !off.backupWorlds());
        assertNotNull(ShellConfig.parse("crash_guard = \"no\"\n").problem());
        // official Mantle: on by default (older files lack the key), off when asked, independent of enabled
        assertTrue(old.officialMantle());
        assertTrue(ShellConfig.defaults().officialMantle());
        ShellConfig noMantle = ShellConfig.parse("official_mantle = false\n");
        assertTrue(!noMantle.officialMantle() && noMantle.enabled() && noMantle.problem() == null);
        assertTrue(ShellConfig.parse("enabled = false\n").officialMantle());
        assertNotNull(ShellConfig.parse("official_mantle = 1\n").problem());
        assertTrue(ShellConfig.defaultText().contains("official_mantle = true"));
        assertTrue(ShellConfig.launchFlagOff("false"));
        assertTrue(ShellConfig.launchFlagOff(" FALSE "));
        assertFalse(ShellConfig.launchFlagOff(null));
        assertFalse(ShellConfig.launchFlagOff("true"));
    }

    @Test
    void warningTextIsSafeForFmlMessageFormat() {
        String s = ShellText.safe("Tinkers' Wood {x} 100% \u2014 done");
        assertFalse(s.contains("'") || s.contains("{") || s.contains("}") || s.contains("%") || s.contains("\u2014"), s);
        String failed = ShellText.engineFailed(List.of(Path.of("a.jar"), Path.of("b c.jar")), new IllegalStateException());
        assertTrue(failed.contains("2 legacy addons were not loaded: a.jar, b c.jar"), failed);
    }

    static byte[] supplierClass(String name) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", new String[]{"java/util/function/Supplier"});
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor get = cw.visitMethod(Opcodes.ACC_PUBLIC, "get", "()Ljava/lang/Object;", null, null);
        get.visitCode();
        get.visitLdcInsn("engine says hi");
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void engineLoaderIsPrivateAndInMemory() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry("x/Hidden.class"));
            z.write(supplierClass("x/Hidden"));
            z.putNextEntry(new ZipEntry("x/list.toml"));
            z.write("a = 1".getBytes(StandardCharsets.UTF_8));
        }
        EngineClassLoader loader = new EngineClassLoader(EngineClassLoader.readJar(new ByteArrayInputStream(bos.toByteArray())), getClass().getClassLoader());
        Object o = loader.loadClass("x.Hidden").getDeclaredConstructor().newInstance();
        assertEquals("engine says hi", ((Supplier<?>) o).get());
        assertEquals("a = 1", new String(loader.getResourceAsStream("x/list.toml").readAllBytes(), StandardCharsets.UTF_8));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("x.Hidden", false, getClass().getClassLoader()));
    }

    /** Collects what the shell hands to FML. */
    static final class RecordingPipeline implements IDiscoveryPipeline {
        final List<ModLoadingIssue> issues = new ArrayList<>();
        int modFiles;

        @Override
        public Optional<IModFile> addPath(List<Path> groupedPaths, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting) {
            modFiles++;
            return Optional.empty();
        }

        @Override
        public Optional<IModFile> addJarContent(JarContents contents, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting) {
            modFiles++;
            return Optional.empty();
        }

        @Override
        public boolean addModFile(IModFile modFile) {
            modFiles++;
            return true;
        }

        @Override
        public IModFile readModFile(JarContents jarContents, ModFileDiscoveryAttributes attributes) {
            return null;
        }

        @Override
        public void addIssue(ModLoadingIssue issue) {
            issues.add(issue);
        }
    }

    @Test
    void engineFailureFallsBackToOneWarningAndNoAddons(@TempDir Path root) throws Exception {
        // a shell root whose engine jar holds no engine class at all: loading it must fail inside the catch-all
        Files.createDirectories(root.resolve("META-INF/neotinkers-bridge"));
        Files.write(root.resolve(NestedJars.ENGINE_JAR), zip(new LinkedHashMap<>(Map.of("readme.txt", "no engine here"))));
        ShellState.INSTANCE.claimed(List.of(root.resolve("a.jar"), root.resolve("b.jar")), ShellConfig.defaults(), root, 0, true);
        try {
            RecordingPipeline pipeline = new RecordingPipeline();
            new ShellDependencyLocator().scanMods(List.of(), pipeline);
            assertEquals(0, pipeline.modFiles);
            assertEquals(1, pipeline.issues.size());
            ModLoadingIssue issue = pipeline.issues.get(0);
            assertEquals(ModLoadingIssue.Severity.WARNING, issue.severity());
            assertTrue(issue.translationKey().contains("2 legacy addons were not loaded: a.jar, b.jar"), issue.translationKey());

            // nothing claimed: the engine jar is never even opened
            ShellState.INSTANCE.claimed(List.of(), ShellConfig.defaults(), root.resolve("does-not-exist"), 0, true);
            RecordingPipeline quiet = new RecordingPipeline();
            new ShellDependencyLocator().scanMods(List.of(), quiet);
            assertTrue(quiet.issues.isEmpty());
        } finally {
            ShellState.INSTANCE.claimed(List.of(), ShellConfig.defaults(), null, 0, true);
        }
    }
}
