package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.toml.Toml;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.Manifest;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * The 1.21.1 environment an addon is verified against: Minecraft (Mojang names, NeoForge patched), NeoForge,
 * FML, the Minecraft libraries, Neo Tinkers', Neo Mantle, optional other mods, and the JDK.
 * Classes are parsed lazily and cached; one instance can be shared by many checks (thread safe).
 * In P2 the loader shell builds this from the game's own module layers instead of a directory.
 */
public final class TargetClasspath implements AutoCloseable {
    /** What a classpath entry provides; used for reports and dependency resolution. */
    public enum Role { MINECRAFT, TINKERS, MANTLE, MOD, LIBRARY, JDK }

    public record Entry(ClassSource source, Role role) {
    }

    /** A mod id provided by the target, with its version as its metadata reports it. */
    public record TargetMod(String modId, String version, String source) {
    }

    private final List<Entry> entries;
    private final List<TargetMod> mods;
    private final Map<String, Optional<ClassInfo>> infos = new ConcurrentHashMap<>();
    private final Map<String, Optional<Entry>> owners = new ConcurrentHashMap<>();
    private final Map<String, ClassNode> nodes = new ConcurrentHashMap<>();
    private final Map<String, java.util.SortedSet<String>> prefixIndex = new ConcurrentHashMap<>();

    /** Sources this classpath closes (a view made by {@link #extend} closes only its own) */
    private final List<Entry> owned;

    private TargetClasspath(List<Entry> entries, List<TargetMod> mods) {
        this(entries, mods, entries);
    }

    private TargetClasspath(List<Entry> entries, List<TargetMod> mods, List<Entry> owned) {
        this.entries = List.copyOf(entries);
        this.mods = List.copyOf(mods);
        this.owned = List.copyOf(owned);
    }

    /**
     * This classpath with more sources in front (the translated classes of legacy addons a dependent addon builds on).
     * Closing the view closes nothing: the caller owns the added sources (they are shared by several views).
     */
    public TargetClasspath extend(List<Entry> more) {
        List<Entry> all = new ArrayList<>(more);
        all.addAll(entries);
        return new TargetClasspath(all, mods, List.of());
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Structure of a class, or null when no entry provides it. */
    public ClassInfo get(String internalName) {
        return infos.computeIfAbsent(internalName, n -> {
            Entry e = owner(n);
            if (e == null) {
                return Optional.empty();
            }
            try {
                byte[] b = e.source().read(n);
                return b == null ? Optional.empty() : Optional.of(ClassInfo.read(b, e.source().label()));
            } catch (IOException | RuntimeException ex) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Full tree of a class including code (for mixin injection point checks), or null. */
    public ClassNode node(String internalName) {
        ClassNode cached = nodes.get(internalName);
        if (cached != null) {
            return cached;
        }
        Entry e = owner(internalName);
        if (e == null) {
            return null;
        }
        try {
            byte[] b = e.source().read(internalName);
            if (b == null) {
                return null;
            }
            ClassNode n = new ClassNode();
            new ClassReader(b).accept(n, ClassReader.SKIP_FRAMES);
            if (nodes.size() > 512) {
                nodes.clear();
            }
            nodes.put(internalName, n);
            return n;
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    public boolean contains(String internalName) {
        return owner(internalName) != null;
    }

    /** Role of the entry providing a class, or null when missing. */
    public Role roleOf(String internalName) {
        Entry e = owner(internalName);
        return e == null ? null : e.role();
    }

    private Entry owner(String internalName) {
        return owners.computeIfAbsent(internalName, n -> {
            for (Entry e : entries) {
                if (e.source().contains(n)) {
                    return Optional.of(e);
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    public List<Entry> entries() {
        return entries;
    }

    /** All class names below a package prefix across jar entries (used for Forge counterpart lookup). */
    public java.util.SortedSet<String> classNamesWithPrefix(String prefix) {
        return prefixIndex.computeIfAbsent(prefix, p -> {
            java.util.SortedSet<String> out = new java.util.TreeSet<>();
            for (Entry e : entries) {
                if (e.source() instanceof ClassSource.JarSource js) {
                    for (String n : js.classNames()) {
                        if (n.startsWith(p)) {
                            out.add(n);
                        }
                    }
                }
            }
            return Collections.unmodifiableSortedSet(out);
        });
    }

    public List<TargetMod> mods() {
        return mods;
    }

    public Optional<String> modVersion(String modId) {
        for (TargetMod m : mods) {
            if (m.modId().equals(modId)) {
                return Optional.ofNullable(m.version());
            }
        }
        return Optional.empty();
    }

    public boolean hasMod(String modId) {
        return mods.stream().anyMatch(m -> m.modId().equals(modId));
    }

    @Override
    public void close() throws IOException {
        IOException first = null;
        for (Entry e : owned) {
            try {
                e.source().close();
            } catch (IOException ex) {
                if (first == null) {
                    first = ex;
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    /** Collects jars; the first entry providing a class wins. */
    public static final class Builder {
        private final List<Path> jars = new ArrayList<>();
        private final List<Entry> extra = new ArrayList<>();
        private final List<TargetMod> declaredMods = new ArrayList<>();
        private boolean jdk = true;

        public Builder addJar(Path jar) {
            jars.add(jar);
            return this;
        }

        /** Adds every {@code *.jar} below a directory (sorted, so runs are reproducible). */
        public Builder addDirectory(Path dir) throws IOException {
            try (Stream<Path> s = Files.walk(dir)) {
                s.filter(p -> p.getFileName().toString().endsWith(".jar") && Files.isRegularFile(p))
                        .sorted().forEach(jars::add);
            }
            return this;
        }

        public Builder addSource(ClassSource source, Role role) {
            extra.add(new Entry(source, role));
            return this;
        }

        /** Declares a mod the target provides without adding its classes (for example a mod already loaded by FML). */
        public Builder addMod(String modId, String version, String source) {
            declaredMods.add(new TargetMod(modId, version, source));
            return this;
        }

        public Builder includeJdk(boolean include) {
            this.jdk = include;
            return this;
        }

        public TargetClasspath build() throws IOException {
            List<Entry> entries = new ArrayList<>(extra);
            List<TargetMod> mods = new ArrayList<>(declaredMods);
            boolean minecraft = false;
            for (Path p : jars) {
                ClassSource.JarSource src = (ClassSource.JarSource) ClassSource.jar(p);
                Role role = detectRole(src);
                minecraft |= role == Role.MINECRAFT || src.contains("net/minecraft/world/item/ItemStack");
                entries.add(new Entry(src, role));
                mods.addAll(readMods(src));
            }
            for (Entry e : extra) {
                minecraft |= e.source().contains("net/minecraft/world/item/ItemStack");
            }
            if (minecraft && mods.stream().noneMatch(m -> m.modId().equals("minecraft"))) {
                mods.add(new TargetMod("minecraft", "1.21.1", "classpath"));
            }
            if (jdk) {
                entries.add(new Entry(ClassSource.jdk(), Role.JDK));
            }
            return new TargetClasspath(entries, mods);
        }

        private static Role detectRole(ClassSource.JarSource src) {
            if (src.contains("net/minecraft/world/item/ItemStack")) {
                return Role.MINECRAFT;
            }
            if (src.contains("slimeknights/tconstruct/TConstruct")) {
                return Role.TINKERS;
            }
            if (src.contains("slimeknights/mantle/Mantle")) {
                return Role.MANTLE;
            }
            try {
                if (src.resource("META-INF/neoforge.mods.toml") != null) {
                    return src.contains("net/neoforged/neoforge/common/NeoForge") ? Role.MINECRAFT : Role.MOD;
                }
            } catch (IOException e) {
                // fall through
            }
            return Role.LIBRARY;
        }

        private static List<TargetMod> readMods(ClassSource src) {
            List<TargetMod> out = new ArrayList<>();
            try {
                byte[] t = src.resource("META-INF/neoforge.mods.toml");
                if (t == null) {
                    return out;
                }
                String jarVersion = null;
                byte[] mf = src.resource("META-INF/MANIFEST.MF");
                if (mf != null) {
                    jarVersion = new Manifest(new ByteArrayInputStream(mf)).getMainAttributes().getValue("Implementation-Version");
                }
                Map<String, Object> toml = Toml.parse(new String(t, StandardCharsets.UTF_8));
                if (toml.get("mods") instanceof List<?> l) {
                    for (Object o : l) {
                        if (o instanceof Map<?, ?> m && m.get("modId") instanceof String id) {
                            String v = m.get("version") instanceof String s ? s : null;
                            if (v != null && v.contains("${file.jarVersion}")) {
                                v = jarVersion == null ? null : v.replace("${file.jarVersion}", jarVersion);
                            }
                            out.add(new TargetMod(id, v, src.label()));
                        }
                    }
                }
            } catch (IOException | Toml.TomlException | RuntimeException e) {
                // unreadable metadata: the jar still contributes classes
            }
            return Collections.unmodifiableList(out);
        }
    }
}
