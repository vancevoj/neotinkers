package neotinkers.bridge.translator.verify;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.jar.MixinConfig;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.util.Json;
import neotinkers.bridge.translator.util.Names;
import neotinkers.bridge.translator.verify.MixinIssue.Kind;
import neotinkers.bridge.translator.verify.MixinIssue.Severity;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates remapped mixins against the real 1.21.1 classes: config and class presence, target classes, injector
 * method selectors, {@code @At} INVOKE/FIELD/NEW targets (resolved and searched in the target method body),
 * {@code @Shadow}, {@code @Overwrite}, {@code @Accessor} and {@code @Invoker}. Selectors go through the
 * (remapped) refmap exactly like Mixin does. Locals, ordinals and slices are not checked.
 */
public final class MixinChecker {
    private static final Set<String> INJECTORS = Set.of("Inject", "Redirect", "ModifyVariable", "ModifyArg", "ModifyArgs",
            "ModifyConstant", "WrapOperation", "WrapWithCondition", "ModifyExpressionValue", "ModifyReturnValue",
            "ModifyReceiver", "WrapMethod");
    private static final Set<String> MEMBER_POINTS = Set.of("INVOKE", "INVOKE_ASSIGN", "FIELD", "NEW");

    private final TargetClasspath target;
    private final Resolver resolver;
    private final ForgeCoverage forge;
    private final JarModel jar;
    private final Map<String, Map<String, String>> refmap = new HashMap<>();
    private final List<MixinIssue> issues = new ArrayList<>();

    MixinChecker(TargetClasspath target, Resolver resolver, ForgeCoverage forge, JarModel jar, AddonRemapper.Result remapped) {
        this(target, resolver, forge, jar, remapped.refmaps());
    }

    /**
     * @param refmaps refmaps by jar path, already in the names the classes use (for translated addons: after the
     *                legacy rewrite, so the check sees exactly what Mixin will see in game)
     */
    public MixinChecker(TargetClasspath target, Resolver resolver, ForgeCoverage forge, JarModel jar, Map<String, JsonObject> refmaps) {
        this.target = target;
        this.resolver = resolver;
        this.forge = forge;
        this.jar = jar;
        for (JsonObject rm : refmaps.values()) {
            JsonObject mappings = Json.obj(rm, "mappings");
            if (mappings == null) {
                continue;
            }
            for (Map.Entry<String, JsonElement> e : mappings.entrySet()) {
                if (!e.getValue().isJsonObject()) {
                    continue;
                }
                Map<String, String> m = refmap.computeIfAbsent(e.getKey().replace('.', '/'), k -> new HashMap<>());
                for (Map.Entry<String, JsonElement> x : e.getValue().getAsJsonObject().entrySet()) {
                    if (Json.isString(x.getValue())) {
                        m.put(x.getKey(), x.getValue().getAsString());
                    }
                }
            }
        }
    }

    public List<MixinIssue> check(Map<String, ClassNode> own) {
        for (String cfgName : jar.mixinConfigNames()) {
            MixinConfig cfg = jar.mixinConfigs().get(cfgName);
            if (cfg == null || !cfg.present()) {
                boolean exists = jar.entry(cfgName) != null;
                issue(cfgName, null, null, null, null, exists ? Kind.CONFIG_UNREADABLE : Kind.CONFIG_MISSING, Severity.FATAL, RefCategory.S_SELF, null);
                continue;
            }
            if (cfg.plugin() != null) {
                issue(cfgName, null, null, null, null, Kind.MIXIN_PLUGIN, Severity.INFO, RefCategory.S_SELF,
                        "config plugin " + cfg.plugin() + " runs addon code while mixins are prepared");
            }
            // a dedicated server never applies the client mixins. Its game jar carries the client classes NeoForge patches
            // (Minecraft, LevelRenderer...), so it is told apart by client classes nothing patches
            boolean server = !target.contains("net/minecraft/client/renderer/MultiBufferSource") && !target.contains("com/mojang/blaze3d/platform/NativeImage");
            for (MixinConfig.Entry e : cfg.entries()) {
                if (server && e.side() == MixinConfig.Side.CLIENT) {
                    continue;
                }
                ClassNode mn = own.get(e.className());
                if (mn == null) {
                    issue(cfgName, e.className(), null, null, null, Kind.MIXIN_CLASS_MISSING, Severity.FATAL, RefCategory.S_SELF, null);
                    continue;
                }
                checkMixin(cfgName, cfg, mn);
            }
        }
        return issues;
    }

    private void checkMixin(String cfg, MixinConfig config, ClassNode mn) {
        AnnotationNode mixin = annotation(mn.invisibleAnnotations, mn.visibleAnnotations, Verifier.MIXIN);
        if (mixin == null) {
            return;
        }
        boolean pseudo = annotation(mn.invisibleAnnotations, mn.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;") != null;
        List<String> targets = new ArrayList<>();
        for (Object v : list(value(mixin, "value"))) {
            if (v instanceof Type t) {
                targets.add(t.getInternalName());
            }
        }
        for (Object v : list(value(mixin, "targets"))) {
            if (v instanceof String s) {
                targets.add(s.replace('.', '/'));
            }
        }
        for (String t : targets) {
            String ns = Names.namespace(t);
            RefCategory cat = RefCategory.of(t);
            if (ns.equals("forge")) {
                issue(cfg, mn.name, t, null, null, Kind.TARGET_IN_FORGE, Severity.FATAL, RefCategory.B_FORGE, "Forge class, no NeoForge equivalent to mix into");
                continue;
            }
            if (resolver.lookup().isAddon(t)) {
                continue;
            }
            ClassInfo ti = resolver.lookup().find(t);
            if (ti == null) {
                if (pseudo) {
                    issue(cfg, mn.name, t, null, null, Kind.TARGET_MISSING, Severity.INFO, cat, "@Pseudo target absent");
                } else if (cat == RefCategory.D_FOREIGN) {
                    issue(cfg, mn.name, t, null, null, Kind.TARGET_IN_OTHER_MOD, Severity.SILENT, cat, "target mod not installed");
                } else {
                    issue(cfg, mn.name, t, null, null, Kind.TARGET_MISSING, Severity.FATAL, cat, null);
                }
                continue;
            }
            ClassNode tn = target.node(t);
            checkMembers(cfg, config, mn, t, ti, tn, cat);
        }
    }

    private void checkMembers(String cfg, MixinConfig config, ClassNode mn, String t, ClassInfo ti, ClassNode tn, RefCategory cat) {
        for (MethodNode m : mn.methods) {
            for (AnnotationNode a : annotations(m.invisibleAnnotations, m.visibleAnnotations)) {
                String simple = Names.simpleName(a.desc.substring(1, a.desc.length() - 1));
                boolean mixinPkg = a.desc.startsWith("Lorg/spongepowered/") || a.desc.startsWith("Lcom/llamalad7/");
                if (!mixinPkg) {
                    continue;
                }
                if (INJECTORS.contains(simple)) {
                    injector(cfg, config, mn, t, tn, cat, simple, a);
                } else if (simple.equals("Overwrite")) {
                    if (ti.method(m.name, m.desc) == null) {
                        issue(cfg, mn.name, t, "Overwrite", m.name + m.desc, Kind.OVERWRITE_TARGET_MISSING, Severity.FATAL, cat, nowNamed(ti, m.name));
                    }
                } else if (simple.equals("Shadow")) {
                    String name = stripPrefix(m.name, a);
                    if (!resolver.method(t, name, m.desc, ti.isInterface()).found()) {
                        boolean renamable = Names.mentionsForge(m.desc) && new MemberRef(t, name, m.desc, false, false).resolvesModuloLoaderTypes(resolver, forge);
                        issue(cfg, mn.name, t, "Shadow", name + m.desc, Kind.SHADOW_MISSING, Severity.FATAL,
                                renamable ? RefCategory.B_FORGE : cat, renamable ? "matches once Forge types become NeoForge types" : nowNamed(ti, name));
                    }
                } else if (simple.equals("Accessor")) {
                    accessor(cfg, mn, t, ti, cat, m, a);
                } else if (simple.equals("Invoker")) {
                    invoker(cfg, mn, t, ti, cat, m, a);
                }
            }
        }
        // a mixin adding constants to an enum builds them with its own placeholder constructor, which Mixin makes the
        // target's: the target must have that constructor
        for (MethodNode m : mn.methods) {
            if (m.instructions == null || m.name.equals("<init>")) {
                continue;
            }
            for (org.objectweb.asm.tree.AbstractInsnNode insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL
                        && mi.owner.equals(mn.name) && mi.name.equals("<init>") && ti.method("<init>", mi.desc) == null) {
                    issue(cfg, mn.name, t, "new", "<init>" + mi.desc, Kind.ENUM_CONSTRUCTOR_MISSING, Severity.FATAL, cat,
                            "a constant added to the enum is built with a constructor it does not have");
                }
            }
        }
        for (FieldNode f : mn.fields) {
            for (AnnotationNode a : annotations(f.invisibleAnnotations, f.visibleAnnotations)) {
                if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;")) {
                    String name = stripPrefix(f.name, a);
                    if (!resolver.field(t, name, f.desc).found()) {
                        boolean renamable = Names.mentionsForge(f.desc) && new MemberRef(t, name, f.desc, true, false).resolvesModuloLoaderTypes(resolver, forge);
                        issue(cfg, mn.name, t, "Shadow", name + ":" + f.desc, Kind.SHADOW_MISSING, Severity.FATAL,
                                renamable ? RefCategory.B_FORGE : cat, renamable ? "matches once Forge types become NeoForge types" : fieldNamed(ti, name));
                    }
                }
            }
        }
    }

    private void injector(String cfg, MixinConfig config, ClassNode mn, String t, ClassNode tn, RefCategory cat, String kind, AnnotationNode a) {
        Object req = value(a, "require");
        int require = req instanceof Integer i && i >= 0 ? i : config.defaultRequire();
        Severity sev = require > 0 ? Severity.FATAL : Severity.SILENT;
        List<MethodNode> matched = new ArrayList<>();
        for (Object o : list(value(a, "method"))) {
            if (!(o instanceof String raw)) {
                continue;
            }
            String sel = mapped(mn.name, raw);
            if (sel.startsWith("/")) {
                continue;
            }
            List<MethodNode> found = select(tn, sel);
            if (found.isEmpty()) {
                List<MethodNode> renamed = Names.mentionsForge(sel) ? select(tn, Names.normalizeLoaderTypes(sel), true) : List.of();
                issue(cfg, mn.name, t, kind, sel, Kind.TARGET_METHOD_MISSING, sev, renamed.isEmpty() ? cat : RefCategory.B_FORGE,
                        !renamed.isEmpty() ? "matches once Forge types become NeoForge types" : tn == null ? "target bytes unavailable" : nowNamedNode(tn, selectorName(sel)));
                found = renamed;
            }
            matched.addAll(found);
        }
        List<AnnotationNode> ats = new ArrayList<>();
        for (Object o : list(value(a, "at"))) {
            if (o instanceof AnnotationNode an) {
                ats.add(an);
            }
        }
        for (AnnotationNode at : ats) {
            Object v = value(at, "value");
            Object tg = value(at, "target");
            if (!(v instanceof String point) || !MEMBER_POINTS.contains(point) || !(tg instanceof String rawTarget)) {
                continue;
            }
            String ref = mapped(mn.name, rawTarget);
            MemberRef mr = MemberRef.parse(ref, point.equals("NEW"));
            if (mr == null) {
                continue;
            }
            if (!mr.resolves(resolver)) {
                boolean renamable = Names.mentionsForge(ref) && mr.resolvesModuloLoaderTypes(resolver, forge);
                issue(cfg, mn.name, t, kind + " @At(" + point + ")", ref, Kind.AT_TARGET_UNRESOLVED, sev,
                        renamable ? RefCategory.B_FORGE : RefCategory.of(mr.owner), renamable ? "resolves once Forge types become NeoForge types" : null);
                continue;
            }
            if (!matched.isEmpty() && matched.stream().noneMatch(mr::occursIn)) {
                issue(cfg, mn.name, t, kind + " @At(" + point + ")", ref, Kind.AT_TARGET_NOT_IN_METHOD, sev, cat,
                        "not found in " + matched.get(0).name + matched.get(0).desc);
            }
        }
    }

    /** Splits a refmap value such as {@code Lowner;name(desc)} or {@code name:desc} into name and descriptor. */
    private static String[] nameAndDesc(String v) {
        String n = v;
        if (n.startsWith("L") && n.indexOf(';') > 0) {
            n = n.substring(n.indexOf(';') + 1);
        }
        String d = null;
        int p = n.indexOf('(');
        if (p >= 0) {
            d = n.substring(p);
            n = n.substring(0, p);
        } else if (n.indexOf(':') >= 0) {
            d = n.substring(n.indexOf(':') + 1);
            n = n.substring(0, n.indexOf(':'));
        }
        return new String[]{n, d};
    }

    private void accessor(String cfg, ClassNode mn, String t, ClassInfo ti, RefCategory cat, MethodNode m, AnnotationNode a) {
        String raw = value(a, "value") instanceof String s && !s.isEmpty() ? s : inferred(m.name, "get", "is", "set");
        String[] nd = nameAndDesc(mapped(mn.name, raw));
        String name = nd[0];
        Type mt = Type.getMethodType(m.desc);
        String fieldDesc = nd[1] != null ? nd[1] : mt.getArgumentTypes().length == 0 ? mt.getReturnType().getDescriptor()
                : mt.getArgumentTypes()[mt.getArgumentTypes().length - 1].getDescriptor();
        boolean byName = false;
        for (ClassInfo.MemberInfo f : ti.fields()) {
            if (f.name().equals(name)) {
                byName = true;
                if (f.desc().equals(fieldDesc)) {
                    return;
                }
            }
        }
        issue(cfg, mn.name, t, "Accessor", name + ":" + fieldDesc, Kind.ACCESSOR_TARGET_MISSING, Severity.FATAL, cat,
                byName ? "field type changed: " + fieldNamed(ti, name) : "no such field");
    }

    private void invoker(String cfg, ClassNode mn, String t, ClassInfo ti, RefCategory cat, MethodNode m, AnnotationNode a) {
        String raw = value(a, "value") instanceof String s && !s.isEmpty() ? s : inferred(m.name, "call", "invoke");
        String[] nd = nameAndDesc(mapped(mn.name, raw));
        String name = nd[0];
        String desc = nd[1] != null ? nd[1] : m.desc;
        if (name.equals("<init>") || name.startsWith("new") || name.startsWith("create")) {
            if (name.equals("<init>")) {
                desc = Type.getMethodDescriptor(Type.VOID_TYPE, Type.getArgumentTypes(m.desc));
            } else {
                return;
            }
        }
        if (ti.method(name, desc) == null) {
            issue(cfg, mn.name, t, "Invoker", name + desc, Kind.ACCESSOR_TARGET_MISSING, Severity.FATAL, cat, nowNamed(ti, name));
        }
    }

    // ------------------------------------------------------------------ helpers

    private String mapped(String mixinClass, String raw) {
        Map<String, String> m = refmap.get(mixinClass);
        String v = m == null ? null : m.get(raw);
        return v != null ? v : raw;
    }

    private static String selectorName(String sel) {
        String s = sel;
        if (s.startsWith("L") && s.indexOf(';') > 0) {
            s = s.substring(s.indexOf(';') + 1);
        }
        int p = s.indexOf('(');
        return p >= 0 ? s.substring(0, p) : s.replaceAll("[*{].*$", "");
    }

    static List<MethodNode> select(ClassNode tn, String sel) {
        return select(tn, sel, false);
    }

    /**
     * Methods of the target class matching a Mixin target selector (owner, name, optional desc, wildcards).
     * With {@code loaderNormalized} the descriptor comparison ignores Forge versus NeoForge types.
     */
    static List<MethodNode> select(ClassNode tn, String sel, boolean loaderNormalized) {
        List<MethodNode> out = new ArrayList<>();
        if (tn == null) {
            return out;
        }
        String s = sel.trim().replaceAll("\\{[^}]*}$", "");
        if (s.startsWith("L") && s.indexOf(';') > 0) {
            s = s.substring(s.indexOf(';') + 1);
        }
        String desc = null;
        int p = s.indexOf('(');
        if (p >= 0) {
            desc = s.substring(p);
            s = s.substring(0, p);
        } else if (s.indexOf(':') >= 0) {
            desc = s.substring(s.indexOf(':') + 1);
            s = s.substring(0, s.indexOf(':'));
        }
        boolean wildcard = s.endsWith("*");
        String name = wildcard ? s.substring(0, s.length() - 1) : s;
        for (MethodNode m : tn.methods) {
            boolean nameOk = name.isEmpty() || (wildcard ? m.name.startsWith(name) : m.name.equals(name));
            String md = loaderNormalized ? Names.normalizeLoaderTypes(m.desc) : m.desc;
            if (nameOk && (desc == null || desc.equals(md))) {
                out.add(m);
            }
        }
        return out;
    }

    private static String inferred(String method, String... prefixes) {
        for (String p : prefixes) {
            if (method.startsWith(p) && method.length() > p.length()) {
                String r = method.substring(p.length());
                return Character.toLowerCase(r.charAt(0)) + r.substring(1);
            }
        }
        return method;
    }

    private static String stripPrefix(String name, AnnotationNode shadow) {
        String prefix = value(shadow, "prefix") instanceof String s ? s : "shadow$";
        return name.startsWith(prefix) ? name.substring(prefix.length()) : name;
    }

    private static String nowNamed(ClassInfo ti, String name) {
        List<String> d = new ArrayList<>();
        for (ClassInfo.MemberInfo m : ti.methods()) {
            if (m.name().equals(name)) {
                d.add(m.desc());
            }
        }
        return d.isEmpty() ? "no method named " + name : "now " + String.join(" | ", d.subList(0, Math.min(3, d.size())));
    }

    private static String nowNamedNode(ClassNode tn, String name) {
        List<String> d = new ArrayList<>();
        for (MethodNode m : tn.methods) {
            if (m.name.equals(name)) {
                d.add(m.desc);
            }
        }
        return d.isEmpty() ? "no method named " + name : "now " + String.join(" | ", d.subList(0, Math.min(3, d.size())));
    }

    private static String fieldNamed(ClassInfo ti, String name) {
        for (ClassInfo.MemberInfo f : ti.fields()) {
            if (f.name().equals(name)) {
                return "now " + f.desc();
            }
        }
        return "no field named " + name;
    }

    private void issue(String cfg, String mixin, String tgt, String inj, String sel, Kind k, Severity s, RefCategory c, String d) {
        issues.add(new MixinIssue(cfg, mixin, tgt, inj, sel, k, s, c, d));
    }

    static AnnotationNode annotation(List<AnnotationNode> a, List<AnnotationNode> b, String desc) {
        for (AnnotationNode n : annotations(a, b)) {
            if (n.desc.equals(desc)) {
                return n;
            }
        }
        return null;
    }

    static List<AnnotationNode> annotations(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) {
            out.addAll(a);
        }
        if (b != null) {
            out.addAll(b);
        }
        return out;
    }

    static Object value(AnnotationNode a, String key) {
        if (a.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (key.equals(a.values.get(i))) {
                return a.values.get(i + 1);
            }
        }
        return null;
    }

    static List<?> list(Object o) {
        if (o == null) {
            return List.of();
        }
        return o instanceof List<?> l ? l : List.of(o);
    }

    /** An {@code @At} target: {@code Lowner;name(desc)}, {@code Lowner;name:desc} or a class for NEW. */
    record MemberRef(String owner, String name, String desc, boolean field, boolean ctor) {
        static MemberRef parse(String s, boolean isNew) {
            if (isNew) {
                String c = s;
                if (c.contains("(")) {
                    Type rt = Type.getReturnType(c.substring(c.indexOf('(')));
                    c = rt.getSort() == Type.OBJECT ? rt.getInternalName() : null;
                } else if (c.startsWith("L") && c.endsWith(";")) {
                    c = c.substring(1, c.length() - 1);
                }
                return c == null ? null : new MemberRef(c.replace('.', '/'), "<init>", null, false, true);
            }
            if (!s.startsWith("L") || s.indexOf(';') < 0) {
                return null;
            }
            String owner = s.substring(1, s.indexOf(';'));
            String rest = s.substring(s.indexOf(';') + 1);
            int p = rest.indexOf('(');
            if (p >= 0) {
                return new MemberRef(owner, rest.substring(0, p), rest.substring(p), false, false);
            }
            int c = rest.indexOf(':');
            if (c >= 0) {
                return new MemberRef(owner, rest.substring(0, c), rest.substring(c + 1), true, false);
            }
            return null;
        }

        boolean resolves(Resolver r) {
            if (ctor) {
                return r.lookup().find(owner) != null;
            }
            if (field) {
                return r.field(owner, name, desc).found();
            }
            ClassInfo c = r.lookup().find(owner);
            if (c == null) {
                return false;
            }
            return r.method(owner, name, desc, c.isInterface()).found();
        }

        /** True when the member exists once Forge types in owner and descriptor are swapped for NeoForge ones. */
        boolean resolvesModuloLoaderTypes(Resolver r, ForgeCoverage forge) {
            if (ctor) {
                return false;
            }
            String o = owner.startsWith("net/minecraftforge/") ? forge.counterpart(owner) : owner;
            if (o == null || r.lookup().find(o) == null) {
                return false;
            }
            String nd = Names.normalizeLoaderTypes(desc);
            for (String d : r.descriptorsNamed(o, name, !field)) {
                if (Names.normalizeLoaderTypes(d).equals(nd)) {
                    return true;
                }
            }
            return false;
        }

        boolean occursIn(MethodNode m) {
            if (m.instructions == null) {
                return false;
            }
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (ctor && in instanceof TypeInsnNode ti && ti.getOpcode() == org.objectweb.asm.Opcodes.NEW && ti.desc.equals(owner)) {
                    return true;
                }
                if (!ctor && !field && in instanceof MethodInsnNode mi && mi.name.equals(name) && sameDesc(mi.desc)) {
                    return true;
                }
                if (field && in instanceof FieldInsnNode fi && fi.name.equals(name) && sameDesc(fi.desc)) {
                    return true;
                }
            }
            return false;
        }

        private boolean sameDesc(String d) {
            return d.equals(desc) || (Names.mentionsForge(desc) && Names.normalizeLoaderTypes(d).equals(Names.normalizeLoaderTypes(desc)));
        }
    }
}
