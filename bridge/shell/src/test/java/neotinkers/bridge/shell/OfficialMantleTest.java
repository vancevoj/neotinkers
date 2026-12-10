package neotinkers.bridge.shell;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfficialMantleTest {
    static final String OFFICIAL_TOML = """
            modLoader="javafml"
            loaderVersion="[1,)"
            license="MIT"
            [[mods]]
                modId="mantle"
                version="1.12.35"
                displayName="Mantle"
            [[dependencies.mantle]]
                modId="neoforge"
                type="required"
                versionRange="[21.1.265,)"
            """;
    static final String NEO_TOML = """
            modLoader="javafml"
            loaderVersion="[4,)"
            license="MIT"
            [[mods]]
                modId="mantle"
                version="1.21.1-1.21.0-v1.28"
                displayName="Neo Mantle"
            """;
    static final String CERAMICS_TOML = """
            modLoader="javafml"
            loaderVersion="[1,)"
            license="MIT"
            [[mods]]
            modId="ceramics"
            version="1.9.0"
            [[dependencies.ceramics]]
                modId="mantle"
                type="required"
                versionRange="[1.12.34,)"
            """;

    static OfficialMantle.ModJar jar(String name, String toml) {
        return OfficialMantle.parse(Path.of(name), toml);
    }

    @Test
    void constantsMove() {
        assertEquals("mantle_official", MantleRelocator.mapConstant("mantle"));
        assertEquals("mantle_official:block/fluid", MantleRelocator.mapConstant("mantle:block/fluid"));
        assertEquals("#mantle_official:gauges", MantleRelocator.mapConstant("#mantle:gauges"));
        assertEquals("mantle_official/fluid_texture", MantleRelocator.mapConstant("mantle/fluid_texture"));
        assertEquals("slimeknights/mantle_official/Mantle", MantleRelocator.mapConstant("slimeknights/mantle/Mantle"));
        assertEquals("(Lslimeknights/mantle_official/A;)Lslimeknights/mantle_official/b/C;", MantleRelocator.mapConstant("(Lslimeknights/mantle/A;)Lslimeknights/mantle/b/C;"));
        assertEquals("slimeknights.mantle_official.client.X", MantleRelocator.mapConstant("slimeknights.mantle.client.X"));
        assertEquals("slimeknights/mantle_official", MantleRelocator.mapConstant("slimeknights/mantle"));
        // left alone: translation keys, other words, Neo Tinkers' own packages
        assertEquals("command.mantle.tag.empty", MantleRelocator.mapConstant("command.mantle.tag.empty"));
        assertEquals("mantle_book", MantleRelocator.mapConstant("mantle_book"));
        assertEquals("Mantle", MantleRelocator.mapConstant("Mantle"));
        assertEquals("slimeknights/tconstruct/X", MantleRelocator.mapConstant("slimeknights/tconstruct/X"));
        assertEquals("slimeknights/mantlefoo/X", MantleRelocator.mapConstant("slimeknights/mantlefoo/X"));
        assertEquals("neomantle:x", MantleRelocator.mapConstant("neomantle:x"));
    }

    @Test
    void pathsMove() {
        assertEquals("slimeknights/mantle_official/Mantle.class", MantleRelocator.mapPath("slimeknights/mantle/Mantle.class"));
        assertEquals("assets/mantle_official/lang/en_us.json", MantleRelocator.mapPath("assets/mantle/lang/en_us.json"));
        assertEquals("data/mantle_official/mantle_official/fluid_transfer/a.json", MantleRelocator.mapPath("data/mantle/mantle/fluid_transfer/a.json"));
        assertEquals("assets/ceramics/mantle_official/model/block_fluids/x.json", MantleRelocator.mapPath("assets/ceramics/mantle/model/block_fluids/x.json"));
        assertEquals("assets/ceramics/mantle_official/", MantleRelocator.mapPath("assets/ceramics/mantle/"));
        assertEquals("data/mantle_official/tags/block/gauges/attached.json", MantleRelocator.mapPath("data/mantle/tags/block/gauges/attached.json"));
        assertEquals("assets/ceramics/textures/mantle/x.png", MantleRelocator.mapPath("assets/ceramics/textures/mantle/x.png"));
        assertEquals("knightminer/ceramics/Ceramics.class", MantleRelocator.mapPath("knightminer/ceramics/Ceramics.class"));
        assertEquals("META-INF/versions/21/slimeknights/mantle_official/A.class", MantleRelocator.mapPath("META-INF/versions/21/slimeknights/mantle/A.class"));
        assertNull(MantleRelocator.mapPath("META-INF/SIGNER.SF"));
        assertNull(MantleRelocator.mapPath("META-INF/SIGNER.RSA"));
        assertEquals("META-INF/accesstransformer.cfg", MantleRelocator.mapPath("META-INF/accesstransformer.cfg"));
    }

    /** A class that uses Mantle the way real code does: a field type, an ldc of the mod ID and an annotation. */
    static byte[] sampleClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "slimeknights/mantle/Sample", null, "java/lang/Object", null);
        AnnotationVisitor av = cw.visitAnnotation("Lnet/neoforged/fml/common/Mod;", true);
        av.visit("value", "mantle");
        av.visitEnd();
        FieldVisitor fv = cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ID", "Lslimeknights/mantle/Base;", null, null);
        fv.visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ids", "()[Ljava/lang/Object;", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ICONST_4);
        mv.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
        String[] values = {"mantle", "mantle:fluid", "mantle/fluid_texture", "command.mantle.tag.empty"};
        for (int i = 0; i < values.length; i++) {
            mv.visitInsn(Opcodes.DUP);
            mv.visitLdcInsn(i);
            mv.visitLdcInsn(values[i]);
            mv.visitInsn(Opcodes.AASTORE);
        }
        mv.visitLdcInsn(5L); // a long takes two constant pool slots
        mv.visitInsn(Opcodes.POP2);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(6, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void classesMoveAndStayValid() throws IOException {
        byte[] moved = MantleRelocator.relocateClass(sampleClass());
        List<String> seen = new ArrayList<>();
        new ClassReader(moved).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                seen.add(name);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        seen.add("@" + value);
                    }
                };
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                seen.add(descriptor);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitLdcInsn(Object value) {
                        seen.add(String.valueOf(value));
                    }
                };
            }
        }, 0);
        assertEquals(List.of("slimeknights/mantle_official/Sample", "@mantle_official",
                "Lslimeknights/mantle_official/Base;", "0", "mantle_official", "1", "mantle_official:fluid", "2", "mantle_official/fluid_texture",
                "3", "command.mantle.tag.empty", "5"), seen);
        // the JVM accepts the rewritten class file
        Class<?> c = new ClassLoader(null) {
            Class<?> define(byte[] b) {
                return defineClass("slimeknights.mantle_official.Sample", b, 0, b.length);
            }
        }.define(moved);
        assertEquals("slimeknights.mantle_official.Sample", c.getName());
    }

    @Test
    void textAndTomlMove() {
        String model = "{\"loader\": \"mantle:colored_block\", \"textures\": {\"a\": \"mantle:block/fluid\"}, \"tag\": \"#mantle:gauges\", \"modid\": \"mantle\", \"other\": \"neomantle:x\", \"lang\": \"command.mantle.x\"}";
        assertEquals("{\"loader\": \"mantle_official:colored_block\", \"textures\": {\"a\": \"mantle_official:block/fluid\"}, \"tag\": \"#mantle_official:gauges\", \"modid\": \"mantle_official\", \"other\": \"neomantle:x\", \"lang\": \"command.mantle.x\"}",
                MantleRelocator.relocateText("assets/ceramics/models/block/x.json", model));
        String lang = "{\n  \"fluid_type.mantle.honey\": \"Honey\",\n  \"command.mantle.tag.empty\": \"Empty \\\"tag\\\"\"\n}\n";
        String movedLang = MantleRelocator.relocateText("assets/mantle_official/lang/en_us.json", lang);
        assertTrue(movedLang.contains("\"fluid_type.mantle.honey\": \"Honey\""));
        assertTrue(movedLang.contains("\"fluid_type.mantle_official.honey\": \"Honey\""));
        assertTrue(movedLang.contains("\"command.mantle_official.tag.empty\": \"Empty \\\"tag\\\"\""));
        assertTrue(movedLang.trim().endsWith("}"));

        String official = MantleRelocator.relocateModsToml(OFFICIAL_TOML);
        assertTrue(official.contains("modId=\"mantle_official\""), official);
        assertTrue(official.contains("[[dependencies.mantle_official]]"), official);
        assertTrue(official.contains("modId=\"neoforge\""), official);
        String ceramics = MantleRelocator.relocateModsToml(CERAMICS_TOML);
        assertTrue(ceramics.contains("modId=\"ceramics\""), ceramics);
        assertTrue(ceramics.contains("[[dependencies.ceramics]]"), ceramics);
        assertTrue(ceramics.contains("modId=\"mantle_official\""), ceramics);
        OfficialMantle.ModJar parsed = jar("x.jar", ceramics);
        assertEquals("mantle_official", parsed.dependencies().get(0).modId());
    }

    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    static Map<String, byte[]> unzip(byte[] jar) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(jar))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                out.put(e.getName(), z.readAllBytes());
            }
        }
        return out;
    }

    @Test
    void jarsMove() throws IOException {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nImplementation-Title: Mantle\r\n\r\nName: a/B.class\r\nSHA-256-Digest: abc\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        in.put("META-INF/neoforge.mods.toml", OFFICIAL_TOML.getBytes(StandardCharsets.UTF_8));
        in.put("META-INF/SIGNER.SF", new byte[]{1});
        in.put("slimeknights/mantle/Sample.class", sampleClass());
        in.put("assets/mantle/models/block/x.json", "{\"parent\": \"mantle:block/fluid\"}".getBytes(StandardCharsets.UTF_8));
        in.put("assets/mantle/textures/block/fluid.png", new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        Map<String, byte[]> out = unzip(MantleRelocator.relocateJar(zip(in), "Mantle (Mantle.jar)"));
        assertEquals(List.of("META-INF/MANIFEST.MF", "META-INF/neoforge.mods.toml", "slimeknights/mantle_official/Sample.class",
                "assets/mantle_official/models/block/x.json", "assets/mantle_official/textures/block/fluid.png"), new ArrayList<>(out.keySet()));
        String mf = new String(out.get("META-INF/MANIFEST.MF"), StandardCharsets.UTF_8);
        assertTrue(mf.contains("Implementation-Title: Mantle"), mf);
        assertTrue(mf.contains(MantleRelocator.MANIFEST_MARK), mf);
        assertFalse(mf.contains("SHA-256-Digest"), mf);
        assertEquals("{\"parent\": \"mantle_official:block/fluid\"}", new String(out.get("assets/mantle_official/models/block/x.json"), StandardCharsets.UTF_8));
        assertEquals(4, out.get("assets/mantle_official/textures/block/fluid.png").length);
    }

    @Test
    void planPicksOfficialMantleAndItsMods() {
        OfficialMantle.ModJar official = jar("Mantle-1.21.1-1.12.35.jar", OFFICIAL_TOML);
        OfficialMantle.ModJar neo = jar("NeoMantle.jar", NEO_TOML);
        OfficialMantle.ModJar ceramics = jar("Ceramics.jar", CERAMICS_TOML);
        OfficialMantle.ModJar addon = jar("addon.jar", """
                [[mods]]
                modId="tinkers_thing"
                [[dependencies.tinkers_thing]]
                modId="tconstruct"
                type="required"
                [[dependencies.tinkers_thing]]
                modId="mantle"
                type="required"
                """);
        OfficialMantle.ModJar neoLibraryUser = jar("neolib.jar", """
                [[mods]]
                modId="uses_neo_mantle"
                [[dependencies.uses_neo_mantle]]
                modId="mantle"
                type="required"
                versionRange="[1.21.1-1.21.0-v1.28,)"
                """);
        OfficialMantle.ModJar optional = jar("optional.jar", """
                [[mods]]
                modId="optional_user"
                [[dependencies.optional_user]]
                modId="mantle"
                mandatory=false
                """);
        OfficialMantle.ModJar incompatible = jar("incompatible.jar", """
                [[mods]]
                modId="hates_mantle"
                [[dependencies.hates_mantle]]
                modId="mantle"
                type="incompatible"
                """);
        OfficialMantle.Plan plan = OfficialMantle.plan(List.of(ceramics, addon, official, neo, neoLibraryUser, optional, incompatible));
        assertTrue(plan.active());
        assertEquals(List.of(official), plan.official());
        assertEquals(List.of(ceramics, optional), plan.dependents());

        assertFalse(OfficialMantle.plan(List.of(official, ceramics)).active(), "without Neo Mantle nothing is moved");
        assertFalse(OfficialMantle.plan(List.of(neo, ceramics)).active(), "without official Mantle nothing is moved");
        assertTrue(OfficialMantle.isNeoMantle(new OfficialMantle.Mod("mantle", "1.21.1-1.21.0-v29-dev", "Mantle")));
        assertFalse(OfficialMantle.isNeoMantle(new OfficialMantle.Mod("mantle", "1.12.35", "Mantle")));
        assertTrue(OfficialMantle.accepts("[1.12.34,)", "1.12.35"));
        assertFalse(OfficialMantle.accepts("[1.21.1-1.21.0-v1.28,)", "1.12.35"));
        assertTrue(OfficialMantle.accepts("not a range ((", "1.12.35"));
    }

    /** Linkwright switched official Mantle off (renamed to .jar.disabled): loaded only when a mod needs it */
    @Test
    void linkwrightSwitchedOff() throws IOException {
        OfficialMantle.ModJar neo = jar("NeoMantle.jar", NEO_TOML);
        OfficialMantle.ModJar ceramics = jar("Ceramics.jar", CERAMICS_TOML);
        OfficialMantle.ModJar off = jar("Mantle-1.21.1-1.12.35.jar.disabled", OFFICIAL_TOML);
        OfficialMantle.ModJar older = jar("Mantle-1.21.1-1.12.30.jar.disabled", OFFICIAL_TOML.replace("1.12.35", "1.12.30"));
        OfficialMantle.ModJar neoOff = jar("NeoMantle-old.jar.disabled", NEO_TOML);
        List<OfficialMantle.ModJar> enabled = List.of(neo, ceramics);
        OfficialMantle.Plan plain = OfficialMantle.plan(enabled);
        assertFalse(plain.active());

        OfficialMantle.Plan plan = OfficialMantle.linkwrightPlan(plain, enabled, List.of(older, off, neoOff));
        assertTrue(plan.active() && plan.linkwright());
        assertEquals(List.of(off), plan.official(), "the newest switched off official Mantle, never a Neo Mantle");
        assertEquals(List.of(ceramics), plan.dependents());

        assertFalse(OfficialMantle.linkwrightPlan(OfficialMantle.plan(List.of(neo)), List.of(neo), List.of(off)).active(), "nothing needs it: stays off");
        assertFalse(OfficialMantle.linkwrightPlan(OfficialMantle.plan(List.of(ceramics)), List.of(ceramics), List.of(off)).active(), "no Neo Mantle: left to NeoForge");
        assertFalse(OfficialMantle.linkwrightPlan(plain, enabled, List.of(neoOff)).active(), "only a Neo Mantle switched off");

        // the mods folder: only with Linkwright installed and its duplicate check on
        Path dir = Files.createTempDirectory("ntlw");
        try {
            writeJar(dir.resolve("NeoMantle.jar"), NEO_TOML);
            writeJar(dir.resolve("Ceramics.jar"), CERAMICS_TOML);
            writeJar(dir.resolve("Mantle-1.21.1-1.12.35.jar.disabled"), OFFICIAL_TOML);
            assertFalse(OfficialMantle.scan(dir, p -> false, true).active(), "without Linkwright a switched off jar stays off");
            writeJar(dir.resolve("linkwright-1.3.1.jar"), "[[mods]]\nmodId=\"linkwright\"\nversion=\"1.3.1\"\n");
            OfficialMantle.Plan found = OfficialMantle.scan(dir, p -> false, true);
            assertTrue(found.active() && found.linkwright());
            assertEquals("Mantle-1.21.1-1.12.35.jar.disabled", found.official().get(0).fileName());
            assertFalse(OfficialMantle.scan(dir, p -> false, false).active(), "duplicate check off in Linkwright's config");
            assertTrue(OfficialMantle.scan(dir, p -> p.getFileName().toString().startsWith("NeoMantle"), true).active(), "Neo Mantle taken by its own loader still counts");
            writeJar(dir.resolve("Mantle-1.21.1-1.12.36.jar"), OFFICIAL_TOML.replace("1.12.35", "1.12.36"));
            assertFalse(OfficialMantle.scan(dir, p -> !p.getFileName().toString().startsWith("Ceramics"), true).linkwright(),
                    "an official Mantle is switched on (even if taken already): the older switched off copy stays off");
            Files.delete(dir.resolve("Mantle-1.21.1-1.12.36.jar"));

            Path config = dir.resolve("linkwright.toml");
            assertTrue(OfficialMantle.linkwrightDisablesDuplicates(config), "no config: Linkwright's defaults");
            Files.writeString(config, "mode = \"auto\"\ndisableDuplicates = true\n");
            assertTrue(OfficialMantle.linkwrightDisablesDuplicates(config));
            Files.writeString(config, "mode = \"auto\"\ndisableDuplicates = false\n");
            assertFalse(OfficialMantle.linkwrightDisablesDuplicates(config));
            Files.writeString(config, "mode = \"report\"\n");
            assertFalse(OfficialMantle.linkwrightDisablesDuplicates(config));
        } finally {
            try (var s = Files.walk(dir)) {
                for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    private static void writeJar(Path path, String toml) throws IOException {
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(path))) {
            out.putNextEntry(new java.util.zip.ZipEntry("META-INF/neoforge.mods.toml"));
            out.write(toml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
    }

    /**
     * The real jars from #40, when -Dnt.officialMantleJars=DIR points at a folder with Mantle-*.jar and other mods:
     * every class still parses, no reference to the old package is left, and the tomls name mantle_official.
     */
    @Test
    void realJars() throws IOException {
        String dir = System.getProperty("nt.officialMantleJars");
        Assumptions.assumeTrue(dir != null && !dir.isBlank() && Files.isDirectory(Path.of(dir)), "set -PofficialMantleJars=DIR to run");
        try (var s = Files.list(Path.of(dir))) {
            for (Path p : s.filter(x -> x.toString().endsWith(".jar")).toList()) {
                Map<String, byte[]> out = unzip(MantleRelocator.relocateJar(Files.readAllBytes(p), p.getFileName().toString()));
                int classes = 0;
                for (Map.Entry<String, byte[]> e : out.entrySet()) {
                    String name = e.getKey();
                    assertFalse(name.startsWith("slimeknights/mantle/") || name.startsWith("assets/mantle/") || name.startsWith("data/mantle/"), name);
                    if (name.endsWith(".class")) {
                        classes++;
                        ClassReader r = new ClassReader(e.getValue());
                        assertEquals(name, r.getClassName() + ".class");
                        String text = new String(e.getValue(), StandardCharsets.ISO_8859_1);
                        assertFalse(text.contains("slimeknights/mantle/"), name);
                        new ClassReader(e.getValue()).accept(new ClassVisitor(Opcodes.ASM9) {
                        }, 0);
                    }
                }
                String toml = new String(out.get("META-INF/neoforge.mods.toml"), StandardCharsets.UTF_8);
                assertFalse(toml.matches("(?s).*modId\\s*=\\s*\"mantle\".*"), p + ": " + toml);
                System.out.println(p.getFileName() + ": " + classes + " classes, " + out.size() + " entries moved");
            }
        }
    }
}
