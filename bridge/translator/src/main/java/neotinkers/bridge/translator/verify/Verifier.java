package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.remap.RemappedClass;
import neotinkers.bridge.translator.util.Names;
import neotinkers.bridge.translator.verify.ClassInfo.MemberInfo;
import neotinkers.bridge.translator.verify.UnresolvedRef.Kind;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Resolves every class, method and field reference of a remapped addon against a 1.21.1 target classpath
 * (plus the addon itself and its jar-in-jar libraries), following inheritance across jars, and checks mixins,
 * access transformers, supertypes, abstract method obligations and Minecraft overrides.
 * Stateless apart from the shared {@link ForgeCoverage} cache; safe to reuse for many addons.
 */
public final class Verifier {
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    private final TargetClasspath target;
    private final ForgeCoverage forge;

    public Verifier(TargetClasspath target) {
        this.target = target;
        this.forge = new ForgeCoverage(target);
    }

    public ForgeCoverage forgeCoverage() {
        return forge;
    }

    /** Everything the verifier found for one addon. */
    public record Result(List<UnresolvedRef> refs, List<MixinIssue> mixins, List<AtIssue> ats, int datagenClasses,
                         int datagenMethods, Set<String> mixinClasses, int checkedRefs) {
    }

    public Result verify(JarModel jar, AddonRemapper.Result remapped) {
        Map<String, ClassNode> ownNodes = new LinkedHashMap<>();
        Map<String, ClassInfo> ownInfo = new LinkedHashMap<>();
        for (RemappedClass rc : remapped.classes().values()) {
            ownNodes.put(rc.name(), rc.node());
            ownInfo.put(rc.name(), ClassInfo.of(rc.node(), "addon"));
        }
        Map<String, ClassInfo> nestedInfo = new LinkedHashMap<>();
        for (RemappedClass rc : remapped.nestedClasses().values()) {
            nestedInfo.put(rc.name(), ClassInfo.of(rc.node(), "jar-in-jar"));
        }
        ClassLookup lookup = new ClassLookup(ownInfo, nestedInfo, target);
        Resolver resolver = new Resolver(lookup);
        AccessRules access = new AccessRules(remapped.accessTransformer());
        DatagenDetector dg = DatagenDetector.detect(ownNodes, resolver, forge);
        Set<String> mixinClasses = new LinkedHashSet<>();
        for (ClassNode c : ownNodes.values()) {
            if (hasAnnotation(c.invisibleAnnotations, MIXIN) || hasAnnotation(c.visibleAnnotations, MIXIN)) {
                mixinClasses.add(c.name);
            }
        }
        Run run = new Run(lookup, resolver, access, mixinClasses);
        for (RemappedClass rc : remapped.classes().values()) {
            ClassNode c = rc.node();
            boolean classRt = !dg.isDatagenClass(c.name);
            boolean isMixin = mixinClasses.contains(c.name);
            run.structural(c, classRt, isMixin, rc.srgMethods());
            for (MethodNode m : c.methods) {
                boolean rt = !dg.isDatagen(c.name, m);
                String site = c.name + "." + m.name + m.desc;
                run.method(c, m, rt, isMixin, site);
            }
        }
        List<MixinIssue> mixins = new MixinChecker(target, resolver, forge, jar, remapped).check(ownNodes);
        List<AtIssue> ats = AtChecker.check(remapped.accessTransformer(), lookup);
        List<UnresolvedRef> refs = run.results();
        return new Result(refs, mixins, ats, dg.datagenClassCount(), dg.datagenMethodCount(), mixinClasses, run.checked);
    }

    static boolean hasAnnotation(List<AnnotationNode> anns, String desc) {
        if (anns == null) {
            return false;
        }
        for (AnnotationNode a : anns) {
            if (a.desc.equals(desc)) {
                return true;
            }
        }
        return false;
    }

    /** Per addon working state. */
    private final class Run {
        private final ClassLookup lookup;
        private final Resolver resolver;
        private final AccessRules access;
        private final Set<String> mixinClasses;
        private final Map<String, Agg> aggs = new LinkedHashMap<>();
        private final Map<String, Boolean> cleanCache = new HashMap<>();
        int checked;

        Run(ClassLookup lookup, Resolver resolver, AccessRules access, Set<String> mixinClasses) {
            this.lookup = lookup;
            this.resolver = resolver;
            this.access = access;
            this.mixinClasses = mixinClasses;
        }

        void method(ClassNode c, MethodNode m, boolean rt, boolean isMixin, String site) {
            if (m.instructions != null) {
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof MethodInsnNode mi) {
                        methodRef(mi.owner, mi.name, mi.desc, mi.itf, mi.getOpcode(), c.name, site, rt, isMixin);
                    } else if (in instanceof FieldInsnNode fi) {
                        fieldRef(fi.owner, fi.name, fi.desc, fi.getOpcode(), c.name, site, rt, isMixin);
                    } else if (in instanceof TypeInsnNode ti) {
                        classRef(ti.desc, site, rt);
                    } else if (in instanceof MultiANewArrayInsnNode ma) {
                        classRef(ma.desc, site, rt);
                    } else if (in instanceof LdcInsnNode ldc) {
                        constant(ldc.cst, c.name, site, rt, isMixin);
                    } else if (in instanceof InvokeDynamicInsnNode indy) {
                        for (String dc : Names.descClasses(indy.desc)) {
                            classRef(dc, site, rt);
                        }
                        handle(indy.bsm, c.name, site, rt, isMixin);
                        for (Object a : indy.bsmArgs) {
                            constant(a, c.name, site, rt, isMixin);
                        }
                    }
                }
            }
            if (m.tryCatchBlocks != null) {
                for (TryCatchBlockNode tc : m.tryCatchBlocks) {
                    if (tc.type != null) {
                        classRef(tc.type, site, rt);
                    }
                }
            }
        }

        private void constant(Object cst, String from, String site, boolean rt, boolean isMixin) {
            if (cst instanceof Type t) {
                if (t.getSort() == Type.METHOD) {
                    for (String dc : Names.descClasses(t.getDescriptor())) {
                        classRef(dc, site, rt);
                    }
                } else if (t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY) {
                    classRef(t.getInternalName(), site, rt);
                }
            } else if (cst instanceof Handle h) {
                handle(h, from, site, rt, isMixin);
            } else if (cst instanceof ConstantDynamic cd) {
                handle(cd.getBootstrapMethod(), from, site, rt, isMixin);
                for (int i = 0; i < cd.getBootstrapMethodArgumentCount(); i++) {
                    constant(cd.getBootstrapMethodArgument(i), from, site, rt, isMixin);
                }
            }
        }

        private void handle(Handle h, String from, String site, boolean rt, boolean isMixin) {
            switch (h.getTag()) {
                case Opcodes.H_GETFIELD -> fieldRef(h.getOwner(), h.getName(), h.getDesc(), Opcodes.GETFIELD, from, site, rt, isMixin);
                case Opcodes.H_GETSTATIC -> fieldRef(h.getOwner(), h.getName(), h.getDesc(), Opcodes.GETSTATIC, from, site, rt, isMixin);
                case Opcodes.H_PUTFIELD -> fieldRef(h.getOwner(), h.getName(), h.getDesc(), Opcodes.PUTFIELD, from, site, rt, isMixin);
                case Opcodes.H_PUTSTATIC -> fieldRef(h.getOwner(), h.getName(), h.getDesc(), Opcodes.PUTSTATIC, from, site, rt, isMixin);
                case Opcodes.H_INVOKESTATIC -> methodRef(h.getOwner(), h.getName(), h.getDesc(), h.isInterface(), Opcodes.INVOKESTATIC, from, site, rt, isMixin);
                case Opcodes.H_INVOKEINTERFACE -> methodRef(h.getOwner(), h.getName(), h.getDesc(), true, Opcodes.INVOKEINTERFACE, from, site, rt, isMixin);
                default -> methodRef(h.getOwner(), h.getName(), h.getDesc(), h.isInterface(), Opcodes.INVOKEVIRTUAL, from, site, rt, isMixin);
            }
        }

        void methodRef(String owner, String name, String desc, boolean itf, int opcode, String from, String site, boolean rt, boolean isMixin) {
            if (owner.startsWith("[")) {
                return;
            }
            checked++;
            Resolver.Resolution r = resolver.method(owner, name, desc, itf);
            switch (r.status()) {
                case FOUND -> {
                    if (lookup.isAddon(r.declaring().name())) {
                        return;
                    }
                    MemberInfo mm = r.member();
                    boolean wantStatic = opcode == Opcodes.INVOKESTATIC;
                    if (wantStatic != mm.isStatic() && !name.equals("<init>")) {
                        add(Kind.INCOMPATIBLE, "method", attributed(owner, r), name, desc, rt, site,
                                (mm.isStatic() ? "is static now" : "is no longer static") + declaredIn(owner, r), null);
                        return;
                    }
                    if (!isMixin) {
                        checkAccess(owner, r, true, name, desc, from, site, rt, opcode);
                    }
                }
                case MISSING_CLASS -> add(Kind.MISSING_CLASS, "method", owner, name, desc, rt, site, "class missing", null);
                case MISSING_MEMBER -> missingMember(owner, name, desc, true, site, rt);
                case UNKNOWN_HIERARCHY -> unknownHierarchy(owner, name, desc, true, r, site, rt);
                case INCOMPATIBLE_KIND -> add(Kind.INCOMPATIBLE, "method", owner, name, desc, rt, site,
                        itf ? "owner is no longer an interface" : "owner is now an interface", null);
            }
        }

        void fieldRef(String owner, String name, String desc, int opcode, String from, String site, boolean rt, boolean isMixin) {
            if (owner.startsWith("[")) {
                return;
            }
            checked++;
            Resolver.Resolution r = resolver.field(owner, name, desc);
            switch (r.status()) {
                case FOUND -> {
                    if (lookup.isAddon(r.declaring().name())) {
                        return;
                    }
                    MemberInfo f = r.member();
                    boolean wantStatic = opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC;
                    if (wantStatic != f.isStatic()) {
                        add(Kind.INCOMPATIBLE, "field", attributed(owner, r), name, desc, rt, site,
                                (f.isStatic() ? "is static now" : "is no longer static") + declaredIn(owner, r), null);
                        return;
                    }
                    if (!isMixin) {
                        boolean write = opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC;
                        if (write && (f.access() & Opcodes.ACC_FINAL) != 0 && !access.definalized(r.declaring(), f, false)) {
                            add(Kind.INACCESSIBLE, "field", attributed(owner, r), name, desc, rt, site, "field is final" + declaredIn(owner, r), null);
                            return;
                        }
                        checkAccess(owner, r, false, name, desc, from, site, rt, opcode);
                    }
                }
                case MISSING_CLASS -> add(Kind.MISSING_CLASS, "field", owner, name, desc, rt, site, "class missing", null);
                case MISSING_MEMBER -> missingMember(owner, name, desc, false, site, rt);
                case UNKNOWN_HIERARCHY -> unknownHierarchy(owner, name, desc, false, r, site, rt);
                case INCOMPATIBLE_KIND -> add(Kind.INCOMPATIBLE, "field", owner, name, desc, rt, site, "owner kind changed", null);
            }
        }

        private void checkAccess(String owner, Resolver.Resolution r, boolean method, String name, String desc, String from, String site, boolean rt, int opcode) {
            ClassInfo oc = lookup.find(owner);
            if (oc != null && !lookup.isAddon(owner) && !access.classAccessible(oc, from)) {
                add(Kind.INACCESSIBLE, method ? "method" : "field", owner, name, desc, rt, site, "class " + owner + " is not public", null);
                return;
            }
            if (!access.memberAccessible(r.declaring(), r.member(), method, from, resolver, opcode, owner)) {
                boolean prot = (r.member().access() & Opcodes.ACC_PROTECTED) != 0 && resolver.isSubtype(from, r.declaring().name());
                add(Kind.INACCESSIBLE, method ? "method" : "field", attributed(owner, r), name, desc, rt, site,
                        "access is " + accessName(r.member().access()) + (prot ? ", used on a receiver that is not " + from : "")
                                + declaredIn(owner, r), null);
            }
        }

        /** Owner used to report a reference that resolved but cannot be used: the class the code names. */
        private String attributed(String owner, Resolver.Resolution r) {
            String a = resolver.firstExternal(owner);
            return a != null ? a : r.declaring().name();
        }

        private String declaredIn(String owner, Resolver.Resolution r) {
            String a = attributed(owner, r);
            return a.equals(r.declaring().name()) ? "" : ", declared in " + r.declaring().name();
        }

        /**
         * Resolution hit a class that exists nowhere. When only an interface is missing and the superclass chain
         * knows the member name with another descriptor, the real cause is a signature change there, not the
         * missing interface (e.g. a Monster subclass that also implements a GeckoLib interface).
         */
        private void unknownHierarchy(String owner, String name, String desc, boolean method, Resolver.Resolution r, String site, boolean rt) {
            String ref = method ? "method" : "field";
            if (!r.missingInSuperChain()) {
                String chain = resolver.firstExternalSuper(owner);
                if (chain != null && lookup.find(chain) != null) {
                    List<String> now = resolver.descriptorsNamed(chain, name, method);
                    if (!now.isEmpty()) {
                        add(Kind.SIGNATURE_CHANGED, ref, chain, name, desc, rt, site,
                                "now " + String.join(" | ", now.subList(0, Math.min(3, now.size()))) + " (hierarchy also has missing " + r.missingClass() + ")", null);
                        return;
                    }
                }
            }
            add(Kind.MISSING_CLASS, ref, r.missingClass(), name, desc, rt, site, "supertype " + r.missingClass() + " of " + owner + " is missing", null);
        }

        private void missingMember(String owner, String name, String desc, boolean method, String site, boolean rt) {
            String attributed = resolver.firstExternal(owner);
            if (attributed == null) {
                add(Kind.MISSING_MEMBER, method ? "method" : "field", owner, name, desc, rt, site, "not found in the addon's own hierarchy", null);
                return;
            }
            List<String> now = resolver.descriptorsNamed(attributed, name, method);
            if (now.isEmpty()) {
                add(Kind.MISSING_MEMBER, method ? "method" : "field", attributed, name, desc, rt, site, null, null);
            } else {
                add(Kind.SIGNATURE_CHANGED, method ? "method" : "field", attributed, name, desc, rt, site,
                        "now " + String.join(" | ", now.subList(0, Math.min(3, now.size()))), null);
            }
        }

        void classRef(String nameOrDesc, String site, boolean rt) {
            String c = Names.elementClass(nameOrDesc);
            if (c == null || lookup.isAddon(c)) {
                return;
            }
            checked++;
            if (lookup.find(c) == null) {
                add(Kind.MISSING_CLASS, "class", c, null, null, rt, site, null, null);
            }
        }

        void structural(ClassNode c, boolean rt, boolean isMixin, Set<String> srgMethods) {
            String site = c.name;
            List<String> supers = new ArrayList<>();
            if (c.superName != null) {
                supers.add(c.superName);
            }
            if (c.interfaces != null) {
                supers.addAll(c.interfaces);
            }
            boolean complete = true;
            for (int i = 0; i < supers.size(); i++) {
                String s = supers.get(i);
                if (lookup.isAddon(s)) {
                    continue;
                }
                ClassInfo si = lookup.find(s);
                if (si == null) {
                    add(Kind.MISSING_SUPERTYPE, "supertype", s, null, null, rt, site, null, null);
                    complete = false;
                } else if (i == 0 && c.superName != null && (si.isInterface() || (si.isFinal() && !isMixin))) {
                    add(Kind.INCOMPATIBLE, "supertype", s, null, null, rt, site, si.isInterface() ? "superclass is now an interface" : "superclass is final", null);
                } else if ((i > 0 || c.superName == null) && !si.isInterface()) {
                    add(Kind.INCOMPATIBLE, "supertype", s, null, null, rt, site, "implemented type is no longer an interface", null);
                }
            }
            if (isMixin || !complete || !hierarchyComplete(c.name)) {
                return;
            }
            if ((c.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) == 0) {
                abstractObligations(c, rt, site);
            }
            for (String key : srgMethods) {
                lostOverride(c, key, rt, site);
            }
        }

        private boolean hierarchyComplete(String name) {
            return cleanCache.computeIfAbsent(name, n -> {
                for (String s : resolver.supertypes(n)) {
                    if (lookup.find(s) == null) {
                        return false;
                    }
                }
                return true;
            });
        }

        /** Abstract methods inherited from target types that no class in the chain implements. */
        private void abstractObligations(ClassNode c, boolean rt, String site) {
            Map<String, MemberInfo> decided = new LinkedHashMap<>();
            List<ClassInfo> chain = new ArrayList<>();
            for (ClassInfo cur = lookup.find(c.name); cur != null; cur = cur.superName() == null ? null : lookup.find(cur.superName())) {
                chain.add(cur);
                for (MemberInfo m : cur.methods()) {
                    if (m.isStatic() || m.isPrivate() || m.name().startsWith("<")) {
                        continue;
                    }
                    decided.putIfAbsent(m.name() + m.desc(), m);
                }
            }
            Set<String> concrete = new LinkedHashSet<>();
            Map<String, MemberInfo> abstracts = new LinkedHashMap<>();
            for (Map.Entry<String, MemberInfo> e : decided.entrySet()) {
                if (e.getValue().isAbstract()) {
                    abstracts.put(e.getKey(), e.getValue());
                } else {
                    concrete.add(e.getKey());
                }
            }
            for (String s : resolver.supertypes(c.name)) {
                ClassInfo ci = lookup.find(s);
                if (ci == null || !ci.isInterface()) {
                    continue;
                }
                for (MemberInfo m : ci.methods()) {
                    if (m.isStatic() || m.isPrivate() || m.name().startsWith("<")) {
                        continue;
                    }
                    String key = m.name() + m.desc();
                    if (!m.isAbstract()) {
                        concrete.add(key);
                    } else if (!decided.containsKey(key)) {
                        abstracts.putIfAbsent(key, m);
                    }
                }
            }
            for (Map.Entry<String, MemberInfo> e : abstracts.entrySet()) {
                if (concrete.contains(e.getKey())) {
                    continue;
                }
                MemberInfo m = e.getValue();
                if (lookup.isAddon(m.owner())) {
                    continue;
                }
                List<String> sameName = new ArrayList<>();
                for (ClassInfo ci : chain) {
                    if (!lookup.isAddon(ci.name())) {
                        break;
                    }
                    for (MemberInfo x : ci.methods()) {
                        if (x.name().equals(m.name()) && !sameName.contains(x.desc())) {
                            sameName.add(x.desc());
                        }
                    }
                }
                String detail = sameName.isEmpty() ? "not implemented" : "addon implements " + String.join(" | ", sameName);
                add(Kind.UNIMPLEMENTED_ABSTRACT, "abstract", m.owner(), m.name(), m.desc(), rt, site, detail, sameName);
            }
        }

        private void lostOverride(ClassNode c, String key, boolean rt, String site) {
            MethodNode own = null;
            for (MethodNode m : c.methods) {
                if ((m.name + m.desc).equals(key)) {
                    own = m;
                }
            }
            if (own == null || (own.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) {
                return;
            }
            String where = null;
            List<String> now = new ArrayList<>();
            for (String s : resolver.supertypes(c.name)) {
                if (lookup.isAddon(s)) {
                    continue;
                }
                ClassInfo ci = lookup.find(s);
                MemberInfo m = ci.method(own.name, own.desc);
                if (m != null && !m.isStatic() && !m.isPrivate()) {
                    return;
                }
                // SRG names only exist on Minecraft members, so blame the first Minecraft supertype
                if (where == null || (!Names.namespace(where).equals("minecraft") && Names.namespace(s).equals("minecraft"))) {
                    where = s;
                }
                for (MemberInfo x : ci.methods()) {
                    if (x.name().equals(own.name) && !now.contains(x.desc())) {
                        now.add(x.desc());
                    }
                }
            }
            if (where == null) {
                return;
            }
            add(Kind.LOST_OVERRIDE, "override", where, own.name, own.desc, rt, site,
                    now.isEmpty() ? "no longer overrides anything" : "supertypes now have " + String.join(" | ", now.subList(0, Math.min(3, now.size()))), null);
        }

        private void add(Kind kind, String refType, String owner, String name, String desc, boolean rt, String site, String detail, List<String> implemented) {
            String key = kind.name() + "|" + refType + "|" + owner + "|" + name + "|" + desc;
            Agg a = aggs.get(key);
            if (a == null) {
                a = new Agg(kind, refType, owner, name, desc, site, detail, implemented);
                aggs.put(key, a);
            }
            if (rt && !a.runtime) {
                a.example = site;
            }
            a.sites++;
            a.runtime |= rt;
        }

        List<UnresolvedRef> results() {
            List<UnresolvedRef> out = new ArrayList<>();
            for (Agg a : aggs.values()) {
                out.add(classify(a));
            }
            // runtime first; within that the categories that prove breakage (A, C) before the shim-able ones (B)
            List<RefCategory> order = List.of(RefCategory.A_MINECRAFT, RefCategory.C_TINKERS, RefCategory.S_SELF,
                    RefCategory.D_FOREIGN, RefCategory.B_FORGE);
            out.sort(Comparator.comparing((UnresolvedRef u) -> !u.runtime()).thenComparing(u -> order.indexOf(u.category()))
                    .thenComparing(u -> -u.sites()).thenComparing(UnresolvedRef::symbol));
            return out;
        }

        private UnresolvedRef classify(Agg a) {
            RefCategory cat;
            ForgeCoverage.Level shim = null;
            String detail = a.detail;
            boolean self = a.name != null && "not found in the addon's own hierarchy".equals(a.detail);
            if (self) {
                cat = RefCategory.S_SELF;
            } else {
                cat = RefCategory.of(a.owner);
                boolean member = a.refType.equals("method") || a.refType.equals("field") || a.refType.equals("abstract");
                if (cat == RefCategory.B_FORGE) {
                    shim = member ? forge.memberLevel(a.owner, a.name, a.desc, !a.refType.equals("field"), resolver) : forge.classLevel(a.owner);
                } else if (member && Names.mentionsForge(a.desc)) {
                    cat = RefCategory.B_FORGE;
                    shim = forge.memberLevel(a.owner, a.name, a.desc, !a.refType.equals("field"), resolver);
                    if (shim != ForgeCoverage.Level.RENAME) {
                        shim = descGroup(a.desc);
                    }
                } else if (a.refType.equals("abstract") && a.implemented != null) {
                    for (String d : a.implemented) {
                        if (Names.mentionsForge(d) && Names.normalizeLoaderTypes(d).equals(Names.normalizeLoaderTypes(a.desc))) {
                            cat = RefCategory.B_FORGE;
                            shim = ForgeCoverage.Level.RENAME;
                        }
                    }
                }
            }
            return new UnresolvedRef(a.kind, cat, a.refType, a.owner, a.name, a.desc, Names.namespace(a.owner == null ? "" : a.owner),
                    a.runtime, a.sites, a.example, detail, shim);
        }

        private ForgeCoverage.Level descGroup(String desc) {
            ForgeCoverage.Level best = ForgeCoverage.Level.RENAME;
            for (String c : Names.descClasses(desc)) {
                if (c.startsWith("net/minecraftforge/")) {
                    ForgeCoverage.Level l = forge.classLevel(c);
                    if (l.ordinal() > best.ordinal()) {
                        best = l;
                    }
                }
            }
            return best == ForgeCoverage.Level.RENAME ? ForgeCoverage.Level.EMULATION_P3 : best;
        }
    }

    private static final class Agg {
        final Kind kind;
        final String refType, owner, name, desc, detail;
        String example;
        final List<String> implemented;
        int sites;
        boolean runtime;

        Agg(Kind kind, String refType, String owner, String name, String desc, String example, String detail, List<String> implemented) {
            this.kind = kind;
            this.refType = refType;
            this.owner = owner;
            this.name = name;
            this.desc = desc;
            this.example = example;
            this.detail = detail;
            this.implemented = implemented;
        }
    }

    private static String accessName(int acc) {
        if ((acc & Opcodes.ACC_PRIVATE) != 0) {
            return "private";
        }
        if ((acc & Opcodes.ACC_PROTECTED) != 0) {
            return "protected";
        }
        return (acc & Opcodes.ACC_PUBLIC) != 0 ? "public" : "package-private";
    }
}
