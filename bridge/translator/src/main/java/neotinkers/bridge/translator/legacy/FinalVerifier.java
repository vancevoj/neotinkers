package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.verify.ClassInfo;
import neotinkers.bridge.translator.verify.ClassLookup;
import neotinkers.bridge.translator.verify.Resolver;
import neotinkers.bridge.translator.verify.TargetClasspath;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks translated classes against the real target: every class, method and field they reference must exist in
 * Minecraft 1.21.1, NeoForge, Neo Tinkers', Neo Mantle, the legacy runtime or the addon itself. Also finds concrete
 * classes that no longer implement an abstract method of a supertype, and methods that used to override a Minecraft
 * method but no longer override anything (they would silently never be called).
 */
public final class FinalVerifier {
    /**
     * {@code NEEDS_MOD}: an addon class extends or implements a class of a mod that is not installed, and a class of
     * the addon that does not depend on that mod creates it. Loading that class then fails verification, so the other
     * mod is a hard dependency even when the addon does not declare it.
     */
    public enum Kind { MISSING_CLASS, MISSING_METHOD, MISSING_FIELD, WRONG_KIND, UNIMPLEMENTED, LOST_OVERRIDE, NEEDS_MOD,
        /** A mixin Mixin would refuse to apply (missing target method, field or injection point): the game would crash */
        MIXIN,
        /** A method overriding one that 1.21.1 made final: loading the class fails with IncompatibleClassChangeError */
        OVERRIDES_FINAL }

    /** One problem; {@code ref} is the referenced symbol, {@code cls} and {@code method} where the addon uses it. */
    public record Issue(Kind kind, String ref, String cls, String method) {
        public String where() {
            return method.isEmpty() ? cls : cls + "." + method;
        }

        @Override
        public String toString() {
            return kind + " " + ref + " (in " + where() + ")";
        }
    }

    private FinalVerifier() {
    }

    /**
     * @param classes    final internal name to class bytes
     * @param srgMethods final class name to {@code name + desc} (final names) of methods that overrode Minecraft
     *                   methods in 1.20.1; may be empty
     */
    public static List<Issue> verify(Map<String, byte[]> classes, TargetClasspath target, Map<String, Set<String>> srgMethods) {
        return verify(classes, target, srgMethods, (owner, member) -> false);
    }

    /**
     * @param opened members the addon's access transformer opens: {@code (declaring class, name)} for fields and
     *               {@code (declaring class, name + desc)} for methods, final names
     */
    public static List<Issue> verify(Map<String, byte[]> classes, TargetClasspath target, Map<String, Set<String>> srgMethods,
                                     java.util.function.BiPredicate<String, String> opened) {
        Map<String, ClassInfo> own = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            own.put(e.getKey(), ClassInfo.read(e.getValue(), "addon"));
        }
        ClassLookup lookup = new ClassLookup(own, Map.of(), target);
        Resolver resolver = new Resolver(lookup);
        Set<String> seen = new HashSet<>();
        List<Issue> issues = new ArrayList<>();
        Map<String, List<String>> missingSupers = new HashMap<>();
        Map<String, Map<String, String>> news = new HashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            String cls = e.getKey();
            Collector col = new Collector(cls, resolver, lookup, issues, seen, opened);
            new ClassReader(e.getValue()).accept(col, ClassReader.SKIP_FRAMES);
            if (!col.missingSupers.isEmpty()) {
                missingSupers.put(cls, col.missingSupers);
            }
            news.put(cls, col.created);
            ClassInfo ci = own.get(cls);
            if (!ci.isInterface() && !ci.isAbstract()) {
                checkAbstract(ci, lookup, issues);
            }
            Set<String> srg = srgMethods.getOrDefault(cls, Set.of());
            if (!srg.isEmpty()) {
                checkOverrides(cls, ci, e.getValue(), srg, lookup, issues);
            }
            if (!ci.isInterface()) {
                checkFinalOverrides(cls, ci, e.getValue(), lookup, issues);
            }
        }
        // hard dependencies on mods that are not installed: a self-contained class creating a class that cannot load
        for (Map.Entry<String, Map<String, String>> d : news.entrySet()) {
            if (missingSupers.containsKey(d.getKey())) {
                continue;
            }
            for (Map.Entry<String, String> c : d.getValue().entrySet()) {
                String created = c.getKey();
                List<String> supers = missingSupers.get(created);
                if (supers != null && !created.equals(d.getKey())) {
                    // "method creates class": the scope check reads the method name before the space
                    issues.add(new Issue(Kind.NEEDS_MOD, supers.get(0), d.getKey(), c.getValue() + " creates " + created));
                }
            }
        }
        return issues;
    }

    /** Collects every reference of one class and resolves it. */
    private static final class Collector extends ClassVisitor {
        private final String cls;
        private final Resolver resolver;
        private final ClassLookup lookup;
        private final List<Issue> issues;
        private final Set<String> seen;
        private String method = "";
        /** Supertypes of this class that do not exist. */
        final List<String> missingSupers = new ArrayList<>();
        /** Addon or other classes this class creates with NEW, and the first method doing it. */
        final Map<String, String> created = new HashMap<>();

        private final java.util.function.BiPredicate<String, String> opened;

        Collector(String cls, Resolver resolver, ClassLookup lookup, List<Issue> issues, Set<String> seen,
                  java.util.function.BiPredicate<String, String> opened) {
            super(Opcodes.ASM9);
            this.opened = opened;
            this.cls = cls;
            this.resolver = resolver;
            this.lookup = lookup;
            this.issues = issues;
            this.seen = seen;
        }


        private void type(String internalName) {
            if (internalName == null) {
                return;
            }
            String n = internalName;
            while (n.startsWith("[")) {
                n = n.substring(1);
            }
            if (n.startsWith("L") && n.endsWith(";")) {
                n = n.substring(1, n.length() - 1);
            } else if (n.length() == 1) {
                return;
            }
            if (lookup.find(n) == null && seen.add("C" + n)) {
                issues.add(new Issue(Kind.MISSING_CLASS, n, cls, method));
            }
        }

        private void desc(String desc) {
            Type t = Type.getType(desc);
            if (t.getSort() == Type.METHOD) {
                for (Type a : t.getArgumentTypes()) {
                    descType(a);
                }
                descType(t.getReturnType());
            } else {
                descType(t);
            }
        }

        private void descType(Type t) {
            if (t.getSort() == Type.ARRAY) {
                t = t.getElementType();
            }
            if (t.getSort() == Type.OBJECT) {
                type(t.getInternalName());
            }
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            superType(superName);
            if (interfaces != null) {
                for (String i : interfaces) {
                    superType(i);
                }
            }
        }

        private void superType(String name) {
            if (name != null && lookup.find(name) == null) {
                missingSupers.add(name);
            }
            type(name);
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            desc(descriptor);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            method = name;
            desc(descriptor);
            return new MethodVisitor(Opcodes.ASM9) {
                // code guarded by a NoSuchFieldError handler: javac's enum switch maps read every constant the addon
                // switched on that way, and one that 1.21.1 dropped just never matches
                private final java.util.Set<org.objectweb.asm.Label> guardStarts = new java.util.HashSet<>();
                private final java.util.Set<org.objectweb.asm.Label> guardEnds = new java.util.HashSet<>();
                private int guarded;

                @Override
                public void visitLabel(org.objectweb.asm.Label label) {
                    if (guardStarts.contains(label)) {
                        guarded++;
                    }
                    if (guardEnds.contains(label)) {
                        guarded--;
                    }
                }

                @Override
                public void visitTypeInsn(int opcode, String type) {
                    if (opcode == Opcodes.NEW) {
                        created.putIfAbsent(type, method);
                    }
                    type(type);
                }

                @Override
                public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                    if (opcode == Opcodes.GETSTATIC && guarded > 0 && descriptor.equals("L" + owner + ";")) {
                        return;
                    }
                    field(owner, name, descriptor);
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                    method(owner, name, descriptor, isInterface);
                }

                @Override
                public void visitInvokeDynamicInsn(String name, String descriptor, Handle bsm, Object... args) {
                    handle(bsm);
                    desc(descriptor);
                    lambdaReceiver(descriptor, bsm, args);
                    lambdaInterface(name, descriptor, bsm, args);
                    for (Object a : args) {
                        if (a instanceof Handle h) {
                            handle(h);
                        } else if (a instanceof Type t) {
                            if (t.getSort() == Type.METHOD) {
                                desc(t.getDescriptor());
                            } else {
                                descType(t);
                            }
                        }
                    }
                }

                @Override
                public void visitLdcInsn(Object value) {
                    if (value instanceof Type t && t.getSort() != Type.METHOD) {
                        descType(t);
                    } else if (value instanceof Handle h) {
                        handle(h);
                    }
                }

                @Override
                public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
                    desc(descriptor);
                }

                @Override
                public void visitTryCatchBlock(org.objectweb.asm.Label start, org.objectweb.asm.Label end, org.objectweb.asm.Label handler, String type) {
                    type(type);
                    if ("java/lang/NoSuchFieldError".equals(type)) {
                        guardStarts.add(start);
                        guardEnds.add(end);
                    }
                }
            };
        }

        /**
         * A method reference on an instance method needs a receiver of the method's class. A legacy type mapped to a
         * runtime class (a 1.20.1 Mantle packet interface) while the receiver stayed a Neo Tinkers' class fails when the
         * lambda is linked: the game would stop, so it is a runtime issue (the addon is skipped instead).
         */
        private void lambdaReceiver(String descriptor, Handle bsm, Object[] args) {
            if (!bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || args.length < 3 || !(args[1] instanceof Handle impl)
                    || !(args[2] instanceof Type instantiated)) {
                return;
            }
            if (impl.getTag() != Opcodes.H_INVOKEVIRTUAL && impl.getTag() != Opcodes.H_INVOKEINTERFACE) {
                return;
            }
            Type[] captured = Type.getArgumentTypes(descriptor);
            Type[] params = instantiated.getArgumentTypes();
            Type receiver = captured.length > 0 ? captured[0] : params.length > 0 ? params[0] : null;
            if (receiver == null || receiver.getSort() != Type.OBJECT) {
                return;
            }
            String r = receiver.getInternalName();
            if (r.equals(impl.getOwner()) || !fullyKnown(r) || resolver.lookup().find(impl.getOwner()) == null || resolver.isSubtype(r, impl.getOwner())) {
                return;
            }
            if (seen.add("L" + r + ">" + impl.getOwner() + "." + impl.getName())) {
                issues.add(new Issue(Kind.WRONG_KIND, impl.getOwner() + "." + impl.getName() + " used on " + r + " (not a " + impl.getOwner() + ")", cls, method));
            }
        }

        /**
         * A lambda is linked against its functional interface's method by name and descriptor. An interface that kept its
         * name while its method changed shape (1.20.1's vertex usage setup took one more argument) links a lambda that
         * fails when called, so it is a runtime issue.
         */
        private void lambdaInterface(String name, String descriptor, Handle bsm, Object[] args) {
            if (!bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || args.length < 3 || !(args[0] instanceof Type sam)) {
                return;
            }
            Type iface = Type.getReturnType(descriptor);
            if (iface.getSort() != Type.OBJECT || lookup.find(iface.getInternalName()) == null) {
                return;
            }
            String owner = iface.getInternalName();
            if (!resolver.method(owner, name, sam.getDescriptor(), true).found() && seen.add("S" + owner + "." + name + sam.getDescriptor())) {
                issues.add(new Issue(Kind.MISSING_METHOD, owner + "." + name + sam.getDescriptor() + " (lambda interface method)", cls, method));
            }
        }

        /** True when every supertype of the class is known (so a missing subtype relation is real) */
        private boolean fullyKnown(String name) {
            for (String t : resolver.supertypes(name)) {
                if (resolver.lookup().find(t) == null) {
                    return false;
                }
            }
            return true;
        }

        private void handle(Handle h) {
            if (h.getTag() <= Opcodes.H_PUTSTATIC) {
                field(h.getOwner(), h.getName(), h.getDesc());
            } else {
                method(h.getOwner(), h.getName(), h.getDesc(), h.isInterface());
            }
        }

        private void field(String owner, String name, String descriptor) {
            if (!seen.add("F" + owner + "." + name + ":" + descriptor)) {
                return;
            }
            Resolver.Resolution r = resolver.field(owner, name, descriptor);
            report(r, owner + "." + name + ":" + descriptor, Kind.MISSING_FIELD);
        }

        private void method(String owner, String name, String descriptor, boolean itf) {
            if (!seen.add("M" + owner + "." + name + descriptor + itf)) {
                return;
            }
            Resolver.Resolution r = resolver.method(owner, name, descriptor, itf);
            report(r, owner + "." + name + descriptor, Kind.MISSING_METHOD);
        }

        private void report(Resolver.Resolution r, String ref, Kind missingKind) {
            switch (r.status()) {
                case FOUND -> {
                    // a member that exists but became private (a 1.20.1 public constructor such as Component.Serializer)
                    if (r.member() != null && (r.member().access() & Opcodes.ACC_PRIVATE) != 0 && r.declaring() != null
                            && !"addon".equals(r.declaring().source())
                            && !opened.test(r.declaring().name(), missingKind == Kind.MISSING_FIELD ? r.member().name() : r.member().name() + r.member().desc())) {
                        issues.add(new Issue(missingKind, ref + " (private in 1.21.1)", cls, method));
                    }
                }
                case UNKNOWN_HIERARCHY -> {
                }
                case MISSING_CLASS -> {
                    if (seen.add("C" + r.missingClass())) {
                        issues.add(new Issue(Kind.MISSING_CLASS, r.missingClass(), cls, method));
                    }
                }
                case MISSING_MEMBER -> issues.add(new Issue(missingKind, ref, cls, method));
                case INCOMPATIBLE_KIND -> issues.add(new Issue(Kind.WRONG_KIND, ref, cls, method));
            }
        }
    }

    /** Abstract methods of supertypes (outside the addon) that the class and its supers do not implement. */
    private static void checkAbstract(ClassInfo c, ClassLookup lookup, List<Issue> issues) {
        Map<String, String> abstracts = new LinkedHashMap<>();
        Set<String> implemented = new HashSet<>();
        Set<String> visited = new HashSet<>();
        List<ClassInfo> todo = new ArrayList<>();
        todo.add(c);
        while (!todo.isEmpty()) {
            ClassInfo cur = todo.remove(todo.size() - 1);
            if (!visited.add(cur.name())) {
                continue;
            }
            for (ClassInfo.MemberInfo m : cur.methods()) {
                if (m.isStatic() || m.isPrivate() || m.name().startsWith("<")) {
                    continue;
                }
                String key = m.name() + m.desc();
                if (m.isAbstract()) {
                    abstracts.putIfAbsent(key, cur.name());
                } else {
                    implemented.add(key);
                }
            }
            if (cur.superName() != null) {
                ClassInfo s = lookup.find(cur.superName());
                if (s != null) {
                    todo.add(s);
                }
            }
            for (String i : cur.interfaces()) {
                ClassInfo s = lookup.find(i);
                if (s != null) {
                    todo.add(s);
                }
            }
        }
        for (Map.Entry<String, String> a : abstracts.entrySet()) {
            if (!implemented.contains(a.getKey()) && !lookup.isOwn(a.getValue())) {
                issues.add(new Issue(Kind.UNIMPLEMENTED, a.getValue() + "." + a.getKey(), c.name(), ""));
            }
        }
    }

    /**
     * Methods that override a final method of a game or mod superclass (1.21.1 made some final, such as
     * {@code AbstractWidget.render}): the JVM refuses to load the class, which crashes the game when it is first used.
     */
    private static void checkFinalOverrides(String cls, ClassInfo c, byte[] bytes, ClassLookup lookup, List<Issue> issues) {
        if (isMixin(bytes)) {
            return;
        }
        Map<String, ClassInfo.MemberInfo> mine = new LinkedHashMap<>();
        for (ClassInfo.MemberInfo m : c.methods()) {
            if (!m.isStatic() && !m.isPrivate() && !m.name().startsWith("<")) {
                mine.put(m.name() + m.desc(), m);
            }
        }
        if (mine.isEmpty()) {
            return;
        }
        Set<String> visited = new HashSet<>();
        String sup = c.superName();
        while (sup != null && visited.add(sup)) {
            ClassInfo s = lookup.find(sup);
            if (s == null) {
                return;
            }
            for (ClassInfo.MemberInfo m : s.methods()) {
                if ((m.access() & org.objectweb.asm.Opcodes.ACC_FINAL) != 0 && !m.isStatic() && !m.isPrivate()
                        && mine.remove(m.name() + m.desc()) != null && !lookup.isOwn(s.name())) {
                    issues.add(new Issue(Kind.OVERRIDES_FINAL, s.name() + "." + m.name() + m.desc(), cls, m.name()));
                }
            }
            sup = s.superName();
        }
    }

    /** Methods that overrode a Minecraft method in 1.20.1 and now override nothing, unless a bridge covers them. */
    private static void checkOverrides(String cls, ClassInfo c, byte[] bytes, Set<String> srg, ClassLookup lookup, List<Issue> issues) {
        // a mixin's methods with Minecraft names are shadows and overwrites of its target, checked by the mixin checker
        if (isMixin(bytes)) {
            return;
        }
        Set<String> declaredAbove = new HashSet<>();
        Set<String> visited = new HashSet<>();
        List<String> todo = new ArrayList<>();
        if (c.superName() != null) {
            todo.add(c.superName());
        }
        todo.addAll(c.interfaces());
        while (!todo.isEmpty()) {
            String n = todo.remove(todo.size() - 1);
            if (!visited.add(n)) {
                continue;
            }
            ClassInfo s = lookup.find(n);
            if (s == null) {
                // a supertype from a mod that is not installed: nothing can be said about what is overridden
                return;
            }
            for (ClassInfo.MemberInfo m : s.methods()) {
                declaredAbove.add(m.name() + m.desc());
            }
            if (s.superName() != null) {
                todo.add(s.superName());
            }
            todo.addAll(s.interfaces());
        }
        Set<String> bridged = bridgedMethods(cls, bytes);
        for (String m : new LinkedHashSet<>(srg)) {
            if (!declaredAbove.contains(m) && !bridged.contains(m) && c.method(name(m), desc(m)) != null) {
                issues.add(new Issue(Kind.LOST_OVERRIDE, cls + "." + m, cls, name(m)));
            }
        }
    }

    private static boolean isMixin(byte[] bytes) {
        org.objectweb.asm.tree.ClassNode n = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG);
        for (java.util.List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(n.visibleAnnotations, n.invisibleAnnotations)) {
            if (list != null && list.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;"))) {
                return true;
            }
        }
        return false;
    }

    /** {@code name + desc} of own methods called from synthetic methods of the same class (override bridges). */
    private static Set<String> bridgedMethods(String cls, byte[] bytes) {
        Set<String> out = new HashSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if ((access & Opcodes.ACC_SYNTHETIC) == 0) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                        if (owner.equals(cls) && opcode != Opcodes.INVOKESTATIC) {
                            out.add(n + d);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
        return out;
    }

    private static String name(String nameAndDesc) {
        return nameAndDesc.substring(0, nameAndDesc.indexOf('('));
    }

    private static String desc(String nameAndDesc) {
        return nameAndDesc.substring(nameAndDesc.indexOf('('));
    }

    /** Where an issue matters. */
    public enum Scope {
        /** Code that runs in game: blocks the addon (or the feature) */
        RUNTIME,
        /** Only runs during data generation, never in game */
        DATAGEN,
        /** Integration with another mod that is not installed; only runs when that mod is present */
        OPTIONAL_MOD,
        /** Client classes, absent on a dedicated server; addons only reach them from client code */
        CLIENT_ONLY
    }

    private static final String[] CLIENT = {"net/minecraft/client/", "com/mojang/blaze3d/", "net/neoforged/neoforge/client/", "org/lwjgl/",
        "com/mojang/realmsclient/"};

    /** Namespaces the bridge provides; a missing class elsewhere belongs to some other mod. */
    private static final String[] PLATFORM = {"java/", "javax/", "jdk/", "sun/", "net/minecraft/", "com/mojang/", "net/neoforged/",
        "slimeknights/", "neotinkers/", "it/unimi/", "com/google/", "org/apache/", "org/slf4j/", "io/netty/", "org/joml/",
        "org/lwjgl/", "org/objectweb/", "cpw/", "net/minecraftforge/"};

    public static Scope scope(Issue i, java.util.function.BiPredicate<String, String> datagen, java.util.function.Predicate<String> ownClass) {
        return scope(i, datagen, ownClass, false);
    }

    /**
     * @param clientTarget the target has the client classes (a client, or a scan): a client class missing there was
     *                     removed in 1.21.1, which only a dedicated server's missing client classes do not mean
     */
    public static Scope scope(Issue i, java.util.function.BiPredicate<String, String> datagen, java.util.function.Predicate<String> ownClass,
                              boolean clientTarget) {
        String method = i.method().indexOf(' ') > 0 ? i.method().substring(0, i.method().indexOf(' ')) : i.method();
        if (datagen.test(i.cls(), method)) {
            return Scope.DATAGEN;
        }
        if (i.kind() == Kind.MIXIN) {
            // a mixin into a client class that is absent (a dedicated server): Mixin only warns about a missing target and
            // the class never loads there, on Forge too
            if (method.equals("TARGET_MISSING") && !clientTarget) {
                for (String c : CLIENT) {
                    if (i.ref().startsWith(c)) {
                        return Scope.CLIENT_ONLY;
                    }
                }
            }
            return Scope.RUNTIME;
        }
        if (i.kind() == Kind.NEEDS_MOD) {
            // JEI classes are only reached from JEI plugins, which JEI itself loads (and only when it is installed)
            if (i.ref().startsWith("mezz/jei/")) {
                return Scope.OPTIONAL_MOD;
            }
            // client classes are absent on a dedicated server; addons reach them only from client code
            for (String c : CLIENT) {
                if (i.ref().startsWith(c) && !clientTarget) {
                    return Scope.CLIENT_ONLY;
                }
            }
            // classes in compat or integration packages are optional integrations the addon guards (ModList checks)
            String where = (i.cls() + " " + i.method()).toLowerCase(java.util.Locale.ROOT);
            return where.contains("compat") || where.contains("integration") ? Scope.OPTIONAL_MOD : Scope.RUNTIME;
        }
        String ref = i.ref();
        String owner = i.kind() == Kind.MISSING_CLASS ? ref : ref.substring(0, Math.max(0, ref.indexOf('.')));
        if (i.kind() == Kind.MISSING_CLASS && !clientTarget) {
            for (String c : CLIENT) {
                if (owner.startsWith(c)) {
                    return Scope.CLIENT_ONLY;
                }
            }
        }
        // a missing member of a class that exists belongs to another mod that is installed (its class resolved): its
        // code runs, so the reference breaks in game (Tinker's Kitchen on Farmer's Delight 1.21.1, whose effect fields
        // changed type). Only a missing class means the other mod is absent and the addon guards that code.
        if (!owner.isEmpty() && !ownClass.test(owner) && i.kind() == Kind.MISSING_CLASS) {
            boolean platform = false;
            for (String p : PLATFORM) {
                if (owner.startsWith(p)) {
                    platform = true;
                    break;
                }
            }
            if (!platform) {
                return Scope.OPTIONAL_MOD;
            }
        }
        return Scope.RUNTIME;
    }

    /** Groups issues by referenced symbol, most common first: the work list for new rules. */
    public static Map<String, Integer> histogram(List<Issue> issues) {
        Map<String, Integer> h = new HashMap<>();
        for (Issue i : issues) {
            h.merge(i.kind() + " " + i.ref(), 1, Integer::sum);
        }
        Map<String, Integer> sorted = new LinkedHashMap<>();
        h.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }
}
