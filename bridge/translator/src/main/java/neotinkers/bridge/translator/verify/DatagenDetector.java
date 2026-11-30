package neotinkers.bridge.translator.verify;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds code that only runs during data generation, so its breakage does not count against runtime.
 * <ul>
 *   <li>class level (as in the survey): classes under a {@code datagen} package, and classes extending
 *       {@code DataProvider} or {@code RecipeBuilder} (also through Forge datagen bases), plus their inner classes;</li>
 *   <li>method level (finer than the survey, which excluded whole classes that mention GatherDataEvent):
 *       methods taking a {@code GatherDataEvent}, and private, synthetic (lambda) methods and inner classes that are
 *       only reached from datagen code.</li>
 * </ul>
 */
public final class DatagenDetector {
    private static final String GATHER_DATA = "Lnet/minecraftforge/data/event/GatherDataEvent;";
    private static final Set<String> DATAGEN_PARAMS = Set.of("Lnet/minecraft/data/recipes/FinishedRecipe;", "Lnet/minecraft/data/DataGenerator;",
            "Lnet/minecraft/data/PackOutput;", "Lnet/minecraft/data/CachedOutput;", "Lnet/minecraftforge/common/data/ExistingFileHelper;");
    private static final Set<String> DATAGEN_BASES = Set.of("net/minecraft/data/DataProvider", "net/minecraft/data/recipes/RecipeBuilder",
            "slimeknights/mantle/recipe/data/AbstractRecipeBuilder",
            "net/minecraft/data/loot/LootTableSubProvider", "net/minecraft/data/loot/BlockLootSubProvider", "net/minecraft/data/loot/EntityLootSubProvider");
    private static final String[] FORGE_DATAGEN_PACKAGES = {
        "net/minecraftforge/common/data/", "net/minecraftforge/client/model/generators/", "net/minecraftforge/data/"
    };

    private final Set<String> classes = new HashSet<>();
    private final Set<String> methods = new HashSet<>();
    /** Static methods by class ({@code name + desc}); static members of a datagen class may be used in game. */
    private final Map<String, Set<String>> staticMethods = new HashMap<>();

    private DatagenDetector() {
    }

    public boolean isDatagenClass(String cls) {
        return classes.contains(cls);
    }

    /**
     * True for code that only runs in data generation. In a data generation class (a provider, a recipe builder, the
     * datagen package) that is every instance method and constructor; its static methods and initializer count only
     * when data generation code alone calls them, because addons keep registries and constants there
     * (a recipe provider holding the recipe serializer register).
     */
    public boolean isDatagen(String cls, MethodNode m) {
        if (methods.contains(cls + "." + m.name + m.desc)) {
            return true;
        }
        return classes.contains(cls) && (m.access & Opcodes.ACC_STATIC) == 0;
    }

    /** Method level check by name only (descriptors change when types are renamed). */
    public boolean isDatagen(String cls, String methodName) {
        String prefix = cls + "." + methodName + "(";
        for (String m : methods) {
            if (m.startsWith(prefix)) {
                return true;
            }
        }
        if (!classes.contains(cls)) {
            return false;
        }
        if (methodName.isEmpty()) {
            // class level references (supertypes, field types) of a data generation class
            return true;
        }
        for (String s : staticMethods.getOrDefault(cls, Set.of())) {
            if (s.startsWith(methodName + "(")) {
                return false;
            }
        }
        return true;
    }

    public int datagenClassCount() {
        return classes.size();
    }

    public int datagenMethodCount() {
        return methods.size();
    }

    public static DatagenDetector detect(Map<String, ClassNode> own, Resolver resolver, ForgeCoverage forge) {
        DatagenDetector d = new DatagenDetector();
        for (ClassNode c : own.values()) {
            if (c.name.toLowerCase(Locale.ROOT).contains("/datagen/") || extendsDatagenBase(c.name, own, resolver, forge)) {
                d.classes.add(c.name);
            }
        }
        for (String n : own.keySet()) {
            int i = n.indexOf('$');
            if (i > 0 && d.classes.contains(n.substring(0, i))) {
                d.classes.add(n);
            }
        }
        // call graph inside the addon: method -> callers, class -> referencing methods
        Map<String, Set<String>> callers = new HashMap<>();
        Map<String, Set<String>> classRefs = new HashMap<>();
        Map<String, MethodNode> byKey = new HashMap<>();
        Map<String, String> classOf = new HashMap<>();
        for (ClassNode c : own.values()) {
            for (MethodNode m : c.methods) {
                String key = c.name + "." + m.name + m.desc;
                if ((m.access & Opcodes.ACC_STATIC) != 0) {
                    d.staticMethods.computeIfAbsent(c.name, k -> new HashSet<>()).add(m.name + m.desc);
                }
                byKey.put(key, m);
                classOf.put(key, c.name);
                // a data generation event, or a parameter type that only data generation has (a 1.20.1 recipe output
                // consumer, a data generator or pack output): public helpers whose callers are in other jars
                if (m.desc.contains(GATHER_DATA) || DATAGEN_PARAMS.stream().anyMatch(m.desc::contains)
                        || (m.signature != null && DATAGEN_PARAMS.stream().anyMatch(m.signature::contains))) {
                    d.methods.add(key);
                }
                if (m.instructions == null) {
                    continue;
                }
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof MethodInsnNode mi && own.containsKey(mi.owner)) {
                        callers.computeIfAbsent(mi.owner + "." + mi.name + mi.desc, k -> new HashSet<>()).add(key);
                        if (!mi.owner.equals(c.name)) {
                            classRefs.computeIfAbsent(mi.owner, k -> new HashSet<>()).add(key);
                        }
                    } else if (in instanceof InvokeDynamicInsnNode indy) {
                        for (Object a : indy.bsmArgs) {
                            if (a instanceof Handle h && own.containsKey(h.getOwner())) {
                                callers.computeIfAbsent(h.getOwner() + "." + h.getName() + h.getDesc(), k -> new HashSet<>()).add(key);
                                if (!h.getOwner().equals(c.name)) {
                                    classRefs.computeIfAbsent(h.getOwner(), k -> new HashSet<>()).add(key);
                                }
                            }
                        }
                    } else if (in instanceof TypeInsnNode ti && own.containsKey(ti.desc) && !ti.desc.equals(c.name)) {
                        classRefs.computeIfAbsent(ti.desc, k -> new HashSet<>()).add(key);
                    } else if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && own.containsKey(fi.owner) && !fi.owner.equals(c.name)) {
                        classRefs.computeIfAbsent(fi.owner, k -> new HashSet<>()).add(key);
                    }
                }
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<String, MethodNode> e : byKey.entrySet()) {
                String key = e.getKey();
                String cls = classOf.get(key);
                MethodNode m = e.getValue();
                if (d.methods.contains(key) || (d.classes.contains(cls) && (m.access & Opcodes.ACC_STATIC) == 0)) {
                    continue;
                }
                // private and synthetic (lambda) methods, and static helpers such as a loot table provider factory;
                // instance methods that are not private may be overrides called from outside the addon
                if ((m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_STATIC)) == 0 || isEntryPoint(m)) {
                    continue;
                }
                Set<String> cs = callers.get(key);
                if (cs != null && !cs.isEmpty() && cs.stream().allMatch(k -> d.isDatagenKey(k, classOf.get(k), byKey.get(k)))) {
                    d.methods.add(key);
                    changed = true;
                } else if ((cs == null || cs.isEmpty()) && (m.access & Opcodes.ACC_STATIC) != 0 && !m.name.startsWith("<")) {
                    // a static helper nothing in the addon calls, in a data generation class or in a class only data
                    // generation uses (a loot table template library): the game never runs it
                    Set<String> refs = classRefs.get(cls);
                    if (d.classes.contains(cls)
                            || (refs != null && !refs.isEmpty() && refs.stream().allMatch(k -> d.isDatagenKey(k, classOf.get(k), byKey.get(k))))) {
                        d.methods.add(key);
                        changed = true;
                    }
                }
            }
            for (ClassNode c : own.values()) {
                if (d.classes.contains(c.name) || !c.name.contains("$")) {
                    continue;
                }
                Set<String> refs = classRefs.get(c.name);
                if (refs != null && !refs.isEmpty() && refs.stream().allMatch(k -> d.isDatagenKey(k, classOf.get(k), byKey.get(k)))) {
                    d.classes.add(c.name);
                    changed = true;
                }
            }
        }
        return d;
    }

    private boolean isDatagenKey(String key, String cls, MethodNode m) {
        return methods.contains(key) || (classes.contains(cls) && m != null && (m.access & Opcodes.ACC_STATIC) == 0);
    }

    /** Static methods other code reaches without a call from the addon: event handlers and the like. */
    private static boolean isEntryPoint(MethodNode m) {
        if (m.name.equals("<clinit>") || m.name.equals("main")) {
            return true;
        }
        for (java.util.List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list != null && !list.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean extendsDatagenBase(String name, Map<String, ClassNode> own, Resolver resolver, ForgeCoverage forge) {
        Deque<String> q = new ArrayDeque<>();
        q.add(name);
        Set<String> seen = new HashSet<>();
        while (!q.isEmpty()) {
            String c = q.poll();
            if (!seen.add(c)) {
                continue;
            }
            if (DATAGEN_BASES.contains(c)) {
                return true;
            }
            if (c.startsWith("net/minecraftforge/")) {
                for (String p : FORGE_DATAGEN_PACKAGES) {
                    if (c.startsWith(p)) {
                        return true;
                    }
                }
                String cp = forge.counterpart(c);
                if (cp != null) {
                    q.add(cp);
                }
                continue;
            }
            ClassInfo ci = resolver.lookup().find(c);
            if (ci == null) {
                continue;
            }
            if (ci.superName() != null) {
                q.add(ci.superName());
            }
            q.addAll(ci.interfaces());
        }
        return false;
    }
}
