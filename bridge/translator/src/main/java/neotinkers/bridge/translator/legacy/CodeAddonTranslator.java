package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.JarTranslator;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.MetadataTranslator;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.remap.RemappedClass;
import neotinkers.bridge.translator.verify.ClassInfo;
import neotinkers.bridge.translator.verify.ClassLookup;
import neotinkers.bridge.translator.verify.DatagenDetector;
import neotinkers.bridge.translator.verify.ForgeCoverage;
import neotinkers.bridge.translator.verify.MixinChecker;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.Resolver;
import neotinkers.bridge.translator.verify.TargetClasspath;
import org.objectweb.asm.tree.ClassNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates one Forge 1.20.1 addon jar with code into a NeoForge 21.1 mod jar: the P2 translation (metadata, data,
 * refmaps, access transformer) plus the legacy class rewrite, then verifies the result against the real target.
 * Free of FML types; the engine calls it and decides from {@link Result#runtimeIssues()} whether the addon loads.
 */
public final class CodeAddonTranslator {
    /**
     * Members NeoForge's access transformer opens, as {@code owner.field} or {@code owner.method(desc)}. In game the
     * bridge reads Minecraft classes before that transformer runs (on the offline target it is already applied), so a
     * field such as {@code CreativeModeTabs.BUILDING_BLOCKS} would look private.
     */
    static final Set<String> NEOFORGE_OPENED = loadNeoForgeOpened();

    private static Set<String> loadNeoForgeOpened() {
        Set<String> out = new HashSet<>();
        // NeoForge's own access transformer, and the one the legacy runtime mod ships for translated addons
        for (String file : List.of("/neotinkers/bridge/neoforge-at.cfg", "/neotinkers/bridge/runtime-at.cfg")) {
            loadOpened(file, out);
        }
        return Set.copyOf(out);
    }

    private static void loadOpened(String file, Set<String> out) {
        try (java.io.InputStream in = CodeAddonTranslator.class.getResourceAsStream(file)) {
            if (in == null) {
                return;
            }
            for (neotinkers.bridge.translator.jar.AccessTransformer.Entry e
                    : new neotinkers.bridge.translator.jar.AccessTransformer(new String(in.readAllBytes(), StandardCharsets.UTF_8)).entries()) {
                if (e.isClass() || e.level().equals("private")) {
                    continue;
                }
                String owner = e.className().replace('.', '/');
                out.add(owner + "." + (e.isWildcard() ? "*" : e.isMethod() ? e.member() + e.desc() : e.member()));
            }
        } catch (java.io.IOException e) {
            // the entries just stay unknown
        }
    }

    /** Mod id of the legacy runtime every code addon depends on. */
    public static final String RUNTIME_MOD_ID = "neotinkers_legacy";
    private static final Pattern TYPE_IN_STRING = Pattern.compile("L([A-Za-z_$][\\w$]*(?:/[\\w$]+)+);");

    /**
     * @param jar            translated jar (classes, metadata, data)
     * @param runtimeIssues  references that would fail in game; empty means fully resolved
     * @param datagenIssues  references only used by data generators (never run in game)
     * @param optionalMods   namespaces of other mods the addon integrates with that are not installed
     * @param counts         what the rewrite changed
     * @param problems       references a rule could not handle (super calls with no bridge and similar)
     * @param droppedNested  jar-in-jar libraries left out (Forge builds that cannot load on NeoForge)
     */
    public record Result(JarTranslator.TranslatedJar jar, List<FinalVerifier.Issue> runtimeIssues, int datagenIssues,
                         Set<String> optionalMods, Map<String, Integer> counts, List<String> problems, List<String> droppedNested) {
    }

    private final SrgTable table;
    private final LegacyRules rules;

    public CodeAddonTranslator(SrgTable table, LegacyRules rules) {
        this.table = table;
        this.rules = rules;
    }

    public Result translate(JarModel jar, TargetClasspath target, TargetVersions versions, String descriptionNote) {
        AddonRemapper remapper = new AddonRemapper(table);
        AddonRemapper.Result remapped = remapper.remap(jar);
        JarTranslator base = new JarTranslator(remapper, new MetadataTranslator(), new DataTranslator());
        JarTranslator.TranslatedJar p2 = base.translate(jar, versions, new JarTranslator.Options(
                new MetadataTranslator.Options(descriptionNote, false, RUNTIME_MOD_ID), true));

        // data generation code never runs in game: found first, then stubbed by the rewrite
        Map<String, Set<String>> srg = new HashMap<>();
        Map<String, ClassNode> own = new LinkedHashMap<>();
        Map<String, ClassInfo> ownInfo = new LinkedHashMap<>();
        for (RemappedClass rc : remapped.classes().values()) {
            Set<String> s = new HashSet<>();
            for (String m : rc.srgMethods()) {
                int paren = m.indexOf('(');
                s.add(m.substring(0, paren) + rules.mapDesc(m.substring(paren)));
            }
            srg.put(rules.mapType(rc.name()), s);
            own.put(rc.name(), rc.node());
            ownInfo.put(rc.name(), ClassInfo.of(rc.node(), "addon"));
        }
        DatagenDetector datagen = DatagenDetector.detect(own, new Resolver(new ClassLookup(ownInfo, Map.of(), target)), new ForgeCoverage(target));

        // classes of the Forge libraries the addon bundles (jar in jar): dropped below, so missing in game even when the
        // loader saw them while looking for mods
        Set<String> bundled = bundledClasses(jar);
        java.util.function.Function<String, ClassInfo> visible = name -> bundled.contains(name) ? null : target.get(name);
        LegacyTranslator legacy = new LegacyTranslator(rules, LegacyTranslator.nodes(visible)).withMethodLookup((cls, nameAndDesc) -> {
            ClassInfo ci = target.get(cls);
            int p = nameAndDesc.indexOf('(');
            return ci != null && p > 0 && ci.method(nameAndDesc.substring(0, p), nameAndDesc.substring(p)) != null;
        }).withStubs(datagen::isDatagen).withMethodList(cls -> {
            ClassInfo ci = target.get(cls);
            List<String> out = new ArrayList<>();
            if (ci != null) {
                ci.methods().forEach(m -> out.add(m.name() + m.desc()));
            }
            return out;
        });
        // refmap selectors by mixin class, translated together with the mixin annotations
        Map<String, Map<String, String>> refmapEntries = new HashMap<>();
        for (com.google.gson.JsonObject rm : remapped.refmaps().values()) {
            com.google.gson.JsonObject mappings = rm.has("mappings") && rm.get("mappings").isJsonObject() ? rm.getAsJsonObject("mappings") : null;
            if (mappings == null) {
                continue;
            }
            for (Map.Entry<String, com.google.gson.JsonElement> e : mappings.entrySet()) {
                if (e.getValue().isJsonObject()) {
                    Map<String, String> m = refmapEntries.computeIfAbsent(e.getKey().replace('.', '/'), k -> new LinkedHashMap<>());
                    for (Map.Entry<String, com.google.gson.JsonElement> x : e.getValue().getAsJsonObject().entrySet()) {
                        if (x.getValue().isJsonPrimitive()) {
                            m.put(x.getKey(), x.getValue().getAsString());
                        }
                    }
                }
            }
        }
        legacy.withRefmap(refmapEntries);
        LegacyTranslator.Result classes = legacy.translate(remapped.classes());
        // field reads whose type changed in another mod's 1.21.1 version (RegistryObject fields became DeferredBlock...)
        Map<String, Integer> fieldFixes = new LinkedHashMap<>();
        Map<String, byte[]> fixedClasses = FieldTypeFixer.fix(classes.classes(), target, fieldFixes);
        if (fixedClasses != classes.classes()) {
            Map<String, Integer> counts = new LinkedHashMap<>(classes.counts());
            fieldFixes.forEach((k, v) -> counts.merge(k, v, Integer::sum));
            classes = new LegacyTranslator.Result(fixedClasses, counts, classes.problems(), classes.rewrittenClasses());
        }

        Map<String, byte[]> entries = new LinkedHashMap<>();
        List<String> droppedNested = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : p2.entries().entrySet()) {
            String name = e.getKey();
            if (name.endsWith(".class")) {
                continue;
            }
            if (name.startsWith("META-INF/jarjar/")) {
                // nested Forge 1.20.1 libraries (MixinExtras for Forge, Registrate...) cannot load on NeoForge
                if (name.endsWith(".jar")) {
                    droppedNested.add(name.substring("META-INF/jarjar/".length()));
                }
                continue;
            }
            if (remapped.refmaps().containsKey(name)) {
                entries.put(name, mapTypesInText(translatedRefmap(remapped.refmaps().get(name), refmapEntries)).getBytes(StandardCharsets.UTF_8));
            } else if (name.equals(JarModel.AT_PATH)) {
                entries.put(name, mapTypesInText(new String(e.getValue(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
            } else {
                entries.put(name, e.getValue());
            }
        }
        for (Map.Entry<String, byte[]> e : classes.classes().entrySet()) {
            entries.put(e.getKey() + ".class", e.getValue());
        }
        clientOnlyMoves(jar, entries);
        ingredientTypeIds(entries);
        JarTranslator.TranslatedJar out = new JarTranslator.TranslatedJar(entries, p2.notes(), p2.dropped(), p2.data());

        // verify, and scope every issue: in game, data generation only, or an integration with a missing mod
        List<FinalVerifier.Issue> runtime = new ArrayList<>();
        Set<String> optional = new TreeSet<>();
        int datagenCount = 0;
        int clientOnly = 0;
        // members NeoForge's and the addon's own access transformers open (both are applied in game)
        Set<String> opened = new HashSet<>(NEOFORGE_OPENED);
        if (remapped.accessTransformer() != null) {
            for (neotinkers.bridge.translator.jar.AccessTransformer.Entry e : remapped.accessTransformer().entries()) {
                if (e.isClass() || e.level().equals("private")) {
                    continue;
                }
                String owner = rules.mapType(e.className().replace('.', '/'));
                opened.add(owner + "." + (e.isWildcard() ? "*" : e.isMethod() ? e.member() + rules.mapDesc(e.desc()) : e.member()));
            }
        }
        java.util.function.BiPredicate<String, String> isOpened = (owner, member) -> opened.contains(owner + "." + member)
                || opened.contains(owner + ".*");
        List<FinalVerifier.Issue> found = FinalVerifier.verify(classes.classes(), target, srg, isOpened);
        // a client or a scan has the client classes (a dedicated server only those NeoForge patches)
        boolean clientTarget = target.contains("net/minecraft/client/renderer/MultiBufferSource") || target.contains("com/mojang/blaze3d/platform/NativeImage");
        // a class missing under a moved package belongs to a mod that is installed under new code (Ice and Fire:
        // Community Edition): the addon's code for that mod runs and breaks, so it is a runtime problem. Mixins stay
        // out: Mixin itself skips a mixin whose target class is missing.
        Set<String> mixins = new HashSet<>();
        for (Map.Entry<String, byte[]> e : classes.classes().entrySet()) {
            if (containsAscii(e.getValue(), "Lorg/spongepowered/asm/mixin/Mixin;")) {
                mixins.add(e.getKey());
            }
        }
        java.util.function.Predicate<FinalVerifier.Issue> movedAway = i -> !mixins.contains(i.cls())
                && rules.isMovedAway(ownerOf(i), target::contains);
        // compat modules (".../compat/<mod>/") that use classes of a mod that is not installed only run with that mod:
        // the addon loads them behind a ModList check, so their other problems are optional too
        Set<String> absentCompat = new HashSet<>();
        for (FinalVerifier.Issue i : found) {
            String root = compatRoot(i.cls());
            if (root != null && !movedAway.test(i)
                    && FinalVerifier.scope(i, (c, m) -> false, classes.classes()::containsKey, clientTarget) == FinalVerifier.Scope.OPTIONAL_MOD) {
                absentCompat.add(root);
            }
        }
        Set<String> unreachable = unreachableCreators(found, classes.classes(), p2.entries());
        // a class whose supertype belongs to a mod that is not installed only loads with that mod (an integration item
        // such as Sakura Tinker's Iron's Spells book or Goety wand): its other problems, and those of its anonymous
        // classes, belong to that integration too
        Map<String, String> absentSuper = new HashMap<>();
        List<FinalVerifier.Issue> movedSupers = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : classes.classes().entrySet()) {
            ClassInfo ci = ClassInfo.read(e.getValue(), "addon");
            List<String> supers = new ArrayList<>(ci.interfaces());
            if (ci.superName() != null) {
                supers.add(0, ci.superName());
            }
            for (String sup : supers) {
                if (classes.classes().containsKey(sup) || target.contains(sup)) {
                    continue;
                }
                FinalVerifier.Issue missing = new FinalVerifier.Issue(FinalVerifier.Kind.MISSING_CLASS, sup, e.getKey(), "");
                if (movedAway.test(missing)) {
                    // extends a class the installed mod no longer has: the class cannot load
                    movedSupers.add(missing);
                    break;
                }
                if (FinalVerifier.scope(missing, (c, m) -> false, classes.classes()::containsKey) == FinalVerifier.Scope.OPTIONAL_MOD) {
                    absentSuper.put(e.getKey(), namespace(missing));
                    break;
                }
            }
        }
        for (FinalVerifier.Issue i : found) {
            if (rules.isUnusedHook(i.method())) {
                continue;
            }
            if (i.kind() == FinalVerifier.Kind.NEEDS_MOD && unreachable.contains(i.cls())) {
                // the class creating the other mod's class is never used by the addon (dead code, Sakura Tinker's unused
                // Embers capability provider): it never loads, so the other mod is not a dependency
                optional.add(namespace(i));
                continue;
            }
            if (i.kind() == FinalVerifier.Kind.LOST_OVERRIDE
                    && rules.isDroppedOverride(i.ref().substring(i.ref().lastIndexOf('.', i.ref().indexOf('(')) + 1))) {
                continue;
            }
            FinalVerifier.Scope sc = FinalVerifier.scope(i, datagen::isDatagen, classes.classes()::containsKey, clientTarget);
            if (sc == FinalVerifier.Scope.OPTIONAL_MOD && movedAway.test(i)) {
                sc = FinalVerifier.Scope.RUNTIME;
            }
            String absent = sc == FinalVerifier.Scope.RUNTIME ? absentSuperOf(i.cls(), absentSuper) : null;
            if (absent != null) {
                optional.add(absent);
                continue;
            }
            if (sc == FinalVerifier.Scope.RUNTIME && absentCompat.contains(compatRoot(i.cls()))) {
                // counted under the absent mod's namespace, already listed by the issue that marked the module
                continue;
            }
            switch (sc) {
                case DATAGEN -> datagenCount++;
                case OPTIONAL_MOD -> optional.add(namespace(i));
                case CLIENT_ONLY -> clientOnly++;
                case RUNTIME -> runtime.add(i);
            }
        }
        for (FinalVerifier.Issue m : movedSupers) {
            if (runtime.stream().noneMatch(r -> r.cls().equals(m.cls()) && r.ref().equals(m.ref()))) {
                runtime.add(m);
            }
        }
        for (FinalVerifier.Issue i : verifyMixins(jar, target, entries, remapped.refmaps().keySet(), classes.classes())) {
            // mixins into client classes count as client only where those classes are absent (dedicated servers)
            if (FinalVerifier.scope(i, (c, m) -> false, classes.classes()::containsKey, clientTarget) == FinalVerifier.Scope.CLIENT_ONLY) {
                clientOnly++;
            } else {
                runtime.add(i);
            }
        }
        return new Result(out, runtime, datagenCount, optional, classes.counts(), classes.problems(), droppedNested);
    }

    /**
     * Mixins of the translated jar against the real target, with the refmaps and names Mixin will see in game. Mixin
     * refuses to apply a mixin whose target method, field or required injection point is gone and stops the game, so
     * every such mixin is a runtime issue (strict mode then skips the addon instead).
     */
    private static List<FinalVerifier.Issue> verifyMixins(JarModel jar, TargetClasspath target, Map<String, byte[]> entries,
                                                          Set<String> refmapNames, Map<String, byte[]> classBytes) {
        if (jar.mixinConfigNames().isEmpty()) {
            return List.of();
        }
        Map<String, com.google.gson.JsonObject> refmaps = new LinkedHashMap<>();
        for (String name : refmapNames) {
            byte[] b = entries.get(name);
            if (b != null) {
                neotinkers.bridge.translator.util.Json.parseObject(b).ifPresent(o -> refmaps.put(name, o));
            }
        }
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        Map<String, ClassInfo> info = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : classBytes.entrySet()) {
            ClassNode n = new ClassNode();
            new org.objectweb.asm.ClassReader(e.getValue()).accept(n, org.objectweb.asm.ClassReader.SKIP_FRAMES);
            nodes.put(e.getKey(), n);
            info.put(e.getKey(), ClassInfo.of(n, "addon"));
        }
        Resolver resolver = new Resolver(new ClassLookup(info, Map.of(), target));
        List<FinalVerifier.Issue> out = new ArrayList<>();
        for (MixinIssue m : new MixinChecker(target, resolver, new ForgeCoverage(target), jar, refmaps).check(nodes)) {
            if (m.severity() != MixinIssue.Severity.FATAL) {
                continue;
            }
            String ref = m.target() == null ? m.config() : m.selector() == null ? m.target() : m.target() + "." + m.selector();
            String where = (m.injector() == null ? m.kind().name() : m.injector()) + (m.detail() == null ? "" : " " + m.detail());
            out.add(new FinalVerifier.Issue(FinalVerifier.Kind.MIXIN, ref, m.mixin() == null ? m.config() : m.mixin(), where));
        }
        return out;
    }

    /**
     * A common mixin that a {@code mixinmove} rule moved onto a client only game class (Forge's ForgeGui, present on a
     * Forge server and never loaded there, became Gui): it goes to the config's client list, so a dedicated server does
     * not try to load the client class, as Forge never loaded the old target there.
     */
    private static void clientOnlyMoves(JarModel jar, Map<String, byte[]> entries) {
        for (String cfgName : jar.mixinConfigNames()) {
            byte[] raw = entries.get(cfgName);
            com.google.gson.JsonObject cfg = raw == null ? null : neotinkers.bridge.translator.util.Json.parseObject(raw).orElse(null);
            if (cfg == null || !cfg.has("mixins") || !cfg.get("mixins").isJsonArray()) {
                continue;
            }
            String pkg = cfg.has("package") ? cfg.get("package").getAsString().replace('.', '/') + "/" : "";
            com.google.gson.JsonArray common = cfg.getAsJsonArray("mixins");
            com.google.gson.JsonArray keep = new com.google.gson.JsonArray();
            List<com.google.gson.JsonElement> moved = new ArrayList<>();
            for (com.google.gson.JsonElement el : common) {
                String path = pkg + el.getAsString().replace('.', '/') + ".class";
                byte[] now = entries.get(path);
                byte[] before = jar.entries().get(path);
                if (now != null && before != null && clientTargets(now) && !clientTargets(before)) {
                    moved.add(el);
                } else {
                    keep.add(el);
                }
            }
            if (moved.isEmpty()) {
                continue;
            }
            com.google.gson.JsonArray client = cfg.has("client") && cfg.get("client").isJsonArray() ? cfg.getAsJsonArray("client") : new com.google.gson.JsonArray();
            moved.forEach(client::add);
            cfg.add("mixins", keep);
            cfg.add("client", client);
            entries.put(cfgName, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(cfg).getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Ids the addon registers Forge custom ingredient serializers under ({@code CraftingHelper.register(id, serializer)},
     * often in common setup): listed in the translated jar so the runtime can register their NeoForge ingredient types
     * while that registry is still open. Ids written as string constants are found; others only work when the addon
     * registers them before the registries close.
     */
    private static void ingredientTypeIds(Map<String, byte[]> entries) {
        java.util.Set<String> ids = new java.util.TreeSet<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (!e.getKey().endsWith(".class")) {
                continue;
            }
            ClassNode n = new ClassNode();
            new org.objectweb.asm.ClassReader(e.getValue()).accept(n, 0);
            for (org.objectweb.asm.tree.MethodNode m : n.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                    if (!(i instanceof org.objectweb.asm.tree.MethodInsnNode call) || !call.name.equals("register")
                            || !call.owner.equals("neotinkers/legacy/forge/common/crafting/LegacyIngredients")) {
                        continue;
                    }
                    // the id is built before the serializer is pushed: the nearest resource location factory before the call
                    for (org.objectweb.asm.tree.AbstractInsnNode b = call.getPrevious(); b != null; b = b.getPrevious()) {
                        if (b instanceof org.objectweb.asm.tree.MethodInsnNode f && f.desc.endsWith(")Lnet/minecraft/resources/ResourceLocation;")) {
                            List<String> strings = new ArrayList<>();
                            for (org.objectweb.asm.tree.AbstractInsnNode a = f.getPrevious(); a instanceof org.objectweb.asm.tree.LdcInsnNode l
                                    && l.cst instanceof String str; a = a.getPrevious()) {
                                strings.add(0, str);
                            }
                            int args = org.objectweb.asm.Type.getArgumentTypes(f.desc).length;
                            if (strings.size() >= args && args == 2) {
                                ids.add(strings.get(strings.size() - 2) + ":" + strings.get(strings.size() - 1));
                            } else if (strings.size() >= args && args == 1) {
                                String id = strings.get(strings.size() - 1);
                                ids.add(id.contains(":") ? id : "minecraft:" + id);
                            }
                            break;
                        }
                    }
                }
            }
        }
        if (!ids.isEmpty()) {
            entries.put("META-INF/neotinkers-legacy/ingredient-types.txt", (String.join("\n", ids) + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Whether every target of a mixin class is a client only game class. */
    private static boolean clientTargets(byte[] bytes) {
        ClassNode n = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE);
        List<String> targets = LegacyRewriter.mixinTargets(n);
        return !targets.isEmpty() && targets.stream().allMatch(t -> t.startsWith("net/minecraft/client/") || t.startsWith("net/neoforged/neoforge/client/"));
    }

    /**
     * Classes behind NEEDS_MOD issues that nothing can reach: no other class of the addon names them (inner class
     * listings aside), they carry no class annotation (annotation scanners such as JEI or event subscribers find those),
     * and no resource names them (services, plugin lists, mixin configs).
     */
    private static Set<String> unreachableCreators(List<FinalVerifier.Issue> issues, Map<String, byte[]> classes, Map<String, byte[]> entries) {
        Set<String> creators = new HashSet<>();
        for (FinalVerifier.Issue i : issues) {
            if (i.kind() == FinalVerifier.Kind.NEEDS_MOD) {
                creators.add(i.cls());
            }
        }
        if (creators.isEmpty()) {
            return Set.of();
        }
        Set<String> referenced = new HashSet<>();
        Set<String> annotated = new HashSet<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            String self = e.getKey();
            ClassNode n = new ClassNode();
            new org.objectweb.asm.ClassReader(e.getValue()).accept(n, org.objectweb.asm.ClassReader.SKIP_FRAMES);
            if ((n.visibleAnnotations != null && !n.visibleAnnotations.isEmpty()) || (n.invisibleAnnotations != null && !n.invisibleAnnotations.isEmpty())) {
                annotated.add(self);
            }
            java.util.function.Consumer<String> name = t -> {
                if (t != null && !t.equals(self)) {
                    referenced.add(t);
                }
            };
            java.util.function.Consumer<String> desc = d -> {
                if (d == null) {
                    return;
                }
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("L([^;<>]+)[;<]").matcher(d);
                while (m.find()) {
                    name.accept(m.group(1));
                }
            };
            name.accept(n.superName);
            n.interfaces.forEach(name);
            desc.accept(n.signature);
            for (org.objectweb.asm.tree.FieldNode f : n.fields) {
                desc.accept(f.desc);
                desc.accept(f.signature);
            }
            for (org.objectweb.asm.tree.MethodNode m : n.methods) {
                desc.accept(m.desc);
                desc.accept(m.signature);
                for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.TypeInsnNode t) {
                        name.accept(t.desc.startsWith("[") ? null : t.desc);
                        desc.accept(t.desc);
                    } else if (insn instanceof org.objectweb.asm.tree.MethodInsnNode mi) {
                        name.accept(mi.owner);
                        desc.accept(mi.desc);
                    } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode fi) {
                        name.accept(fi.owner);
                        desc.accept(fi.desc);
                    } else if (insn instanceof org.objectweb.asm.tree.LdcInsnNode l) {
                        if (l.cst instanceof org.objectweb.asm.Type t) {
                            desc.accept(t.getDescriptor());
                        } else if (l.cst instanceof String str) {
                            name.accept(str.replace('.', '/'));
                        }
                    } else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                        desc.accept(indy.desc);
                        for (Object arg : indy.bsmArgs) {
                            if (arg instanceof org.objectweb.asm.Handle h) {
                                name.accept(h.getOwner());
                                desc.accept(h.getDesc());
                            } else if (arg instanceof org.objectweb.asm.Type t) {
                                desc.accept(t.getDescriptor());
                            }
                        }
                    } else if (insn instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode ma) {
                        desc.accept(ma.desc);
                    }
                }
                if (m.tryCatchBlocks != null) {
                    m.tryCatchBlocks.forEach(tc -> name.accept(tc.type));
                }
            }
        }
        Set<String> out = new HashSet<>();
        for (String c : creators) {
            if (referenced.contains(c) || annotated.contains(c)) {
                continue;
            }
            String dotted = c.replace('/', '.');
            boolean named = false;
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                String k = e.getKey();
                if (k.endsWith(".class") || e.getValue().length > (1 << 20)) {
                    continue;
                }
                String text = new String(e.getValue(), StandardCharsets.ISO_8859_1);
                if (text.contains(dotted) || text.contains(c)) {
                    named = true;
                    break;
                }
            }
            if (!named) {
                out.add(c);
            }
        }
        return out;
    }

    /** Class names inside the addon's nested jars ({@code META-INF/jarjar/*.jar}). */
    private static Set<String> bundledClasses(JarModel jar) {
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, byte[]> e : jar.entries().entrySet()) {
            if (!e.getKey().startsWith("META-INF/jarjar/") || !e.getKey().endsWith(".jar")) {
                continue;
            }
            try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(e.getValue()))) {
                for (java.util.zip.ZipEntry z; (z = zin.getNextEntry()) != null; ) {
                    String n = z.getName();
                    if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                        out.add(n.substring(0, n.length() - ".class".length()));
                    }
                }
            } catch (java.io.IOException ignored) {
                // an unreadable nested jar contributes nothing
            }
        }
        return out;
    }

    /** A refmap with the selectors the mixin rewrite translated, in every mapping context it has. */
    private static String translatedRefmap(com.google.gson.JsonObject original, Map<String, Map<String, String>> translated) {
        com.google.gson.JsonObject rm = original.deepCopy();
        java.util.List<com.google.gson.JsonObject> sections = new ArrayList<>();
        if (rm.has("mappings") && rm.get("mappings").isJsonObject()) {
            sections.add(rm.getAsJsonObject("mappings"));
        }
        if (rm.has("data") && rm.get("data").isJsonObject()) {
            for (Map.Entry<String, com.google.gson.JsonElement> ctx : rm.getAsJsonObject("data").entrySet()) {
                if (ctx.getValue().isJsonObject()) {
                    sections.add(ctx.getValue().getAsJsonObject());
                }
            }
        }
        for (com.google.gson.JsonObject section : sections) {
            for (Map.Entry<String, com.google.gson.JsonElement> e : section.entrySet()) {
                Map<String, String> t = translated.get(e.getKey().replace('.', '/'));
                if (t == null || !e.getValue().isJsonObject()) {
                    continue;
                }
                com.google.gson.JsonObject m = e.getValue().getAsJsonObject();
                for (Map.Entry<String, String> x : t.entrySet()) {
                    if (m.has(x.getKey())) {
                        m.addProperty(x.getKey(), x.getValue());
                    }
                }
            }
        }
        return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(rm);
    }

    /** Type renames inside refmaps and access transformer lines (descriptors written as text). */
    String mapTypesInText(String text) {
        Matcher m = TYPE_IN_STRING.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement("L" + rules.mapType(m.group(1)) + ";"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** First two package levels of the missing symbol, enough to name the other mod. */
    /** "a/b/compat/malum/" for a class in a.b.compat.malum (or integration), else null */
    static String compatRoot(String cls) {
        if (cls == null) {
            return null;
        }
        String[] parts = cls.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            sb.append(parts[i]).append('/');
            String p = parts[i].toLowerCase(java.util.Locale.ROOT);
            if ((p.equals("compat") || p.equals("integration") || p.equals("integrations")) && i + 1 < parts.length - 1) {
                return sb.append(parts[i + 1]).append('/').toString();
            }
        }
        return null;
    }

    /** the absent mod a class needs through its supertype, or through the class an anonymous class is nested in */
    private static String absentSuperOf(String cls, Map<String, String> absentSuper) {
        String c = cls;
        while (true) {
            String ns = absentSuper.get(c);
            if (ns != null) {
                return ns;
            }
            int d = c.lastIndexOf('$');
            if (d < 0 || d == c.length() - 1 || !c.substring(d + 1).chars().allMatch(Character::isDigit)) {
                return null;
            }
            c = c.substring(0, d);
        }
    }

    /** The class an issue is about: the missing class, or the owner of the missing member */
    private static String ownerOf(FinalVerifier.Issue i) {
        String ref = i.ref();
        return i.kind() == FinalVerifier.Kind.MISSING_CLASS ? ref : ref.substring(0, Math.max(0, ref.indexOf('.')));
    }

    private static boolean containsAscii(byte[] data, String text) {
        byte[] t = text.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i + t.length <= data.length; i++) {
            for (int j = 0; j < t.length; j++) {
                if (data[i + j] != t[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static String namespace(FinalVerifier.Issue i) {
        String ref = i.ref();
        String owner = i.kind() == FinalVerifier.Kind.MISSING_CLASS ? ref : ref.substring(0, Math.max(0, ref.indexOf('.')));
        String[] parts = owner.split("/");
        return parts.length >= 2 ? parts[0] + "/" + parts[1] : owner;
    }
}
