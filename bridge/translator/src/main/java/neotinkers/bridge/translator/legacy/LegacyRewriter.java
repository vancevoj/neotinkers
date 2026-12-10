package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.legacy.LegacyRules.Action;
import neotinkers.bridge.translator.legacy.LegacyRules.ArgSource;
import neotinkers.bridge.translator.legacy.LegacyRules.MemberRule;
import neotinkers.bridge.translator.legacy.LegacyRules.OverrideRule;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies the member rules of {@link LegacyRules} to one class tree (old names, after the SRG remap): renames,
 * static helper redirects, constructor factories, override bridges, super call bridges and the Forge style mod
 * constructor. Type renames happen afterwards in {@link LegacyTranslator}.
 * <p>
 * Every change is counted and every reference a rule could not handle is recorded, so the report can say exactly
 * what was rewritten and what is left.
 */
public final class LegacyRewriter {
    /** Forge's mod annotation and loading context, as the addon has them (before type renames). */
    static final String FORGE_MOD = "Lnet/minecraftforge/fml/common/Mod;";
    static final String FORGE_CONTEXT = "net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext";
    static final String FORGE_SUBSCRIBER = "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;";
    static final String FORGE_SUBSCRIBE_EVENT = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    private final LegacyRules rules;
    private final Hierarchy hierarchy;
    /** The addon's classes by old name, to leave calls alone that resolve to the addon's own methods. */
    private final Map<String, ClassNode> addon;

    /** Totals across all classes this rewriter handled. */
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();

    /** Whether a class outside the addon (final name) declares a method (name + descriptor); unknown means no. */
    private java.util.function.BiPredicate<String, String> declaresMethod = (cls, method) -> false;

    public LegacyRewriter withMethodLookup(java.util.function.BiPredicate<String, String> declares) {
        this.declaresMethod = declares;
        return this;
    }

    public LegacyRewriter(LegacyRules rules, Hierarchy hierarchy, Map<String, ClassNode> addonClasses) {
        this.rules = rules;
        this.hierarchy = hierarchy;
        this.addon = addonClasses;
    }

    /**
     * True when {@code owner} or one of its addon superclasses declares the method itself: such a call reaches addon
     * code (an override of the old signature), so redirecting or bridging it would skip that code or loop.
     */
    private boolean declaredInAddon(String owner, String name, String desc) {
        String c = owner;
        while (c != null) {
            ClassNode n = addon.get(c);
            if (n == null) {
                return false;
            }
            for (MethodNode m : n.methods) {
                if (m.name.equals(name) && m.desc.equals(desc)) {
                    return true;
                }
            }
            c = n.superName;
        }
        return false;
    }

    public Map<String, Integer> counts() {
        return counts;
    }

    /** References no rule could handle (super calls to changed members and similar), with the class they are in. */
    public List<String> problems() {
        return problems;
    }

    private void count(String what) {
        counts.merge(what, 1, Integer::sum);
    }

    /** Rewrites the class in place. Returns true when anything changed. */
    public boolean rewrite(ClassNode c) {
        int before = total();
        retypeGenericBridges(c);
        renameAnnotationEnums(c);
        swapInterfaces(c);
        Map<String, MethodNode> superBridges = new LinkedHashMap<>();
        for (MethodNode m : new ArrayList<>(c.methods)) {
            if (m.instructions != null && m.instructions.size() > 0) {
                rewriteMethod(c, m, superBridges);
            }
        }
        c.methods.addAll(superBridges.values());
        renameFinalOverrides(c);
        addOverrideBridges(c);
        implementMissing(c);
        adaptModConstructor(c);
        dropListenersOfMissingEvents(c);
        dropEmptySubscriber(c);
        skipConfigUnloading(c);
        collectConsumerHooks(c);
        return total() != before;
    }

    private int total() {
        int t = 0;
        for (int v : counts.values()) {
            t += v;
        }
        return t;
    }

    /* Owner matching */

    private boolean ownerMatches(String ruleOwner, String insnOwner) {
        String finalRule = rules.mapType(ruleOwner);
        String finalOwner = insnOwner.startsWith("[") ? insnOwner : rules.mapType(insnOwner);
        return finalRule.equals(finalOwner) || ruleOwner.equals(insnOwner) || hierarchy.isSubtype(finalOwner, finalRule);
    }

    private MemberRule methodRule(String owner, String name, String desc) {
        for (MemberRule r : rules.methodRules(name)) {
            if ((r.anyDesc() || r.desc().equals(desc)) && ownerMatches(r.owner(), owner)) {
                return r;
            }
        }
        return null;
    }

    private MemberRule fieldRule(String owner, String name, String desc) {
        for (MemberRule r : rules.fieldRules(name)) {
            if ((r.anyDesc() || r.desc().equals(desc)) && ownerMatches(r.owner(), owner)) {
                return r;
            }
        }
        return null;
    }

    private MemberRule constructorRule(String owner, String desc) {
        for (MemberRule r : rules.constructorRules(owner)) {
            if (r.desc().equals(desc)) {
                return r;
            }
        }
        return null;
    }

    private OverrideRule overrideRule(String owner, String name, String oldDesc) {
        for (OverrideRule r : rules.overrideRules(name + oldDesc)) {
            if (ownerMatches(r.owner(), owner)) {
                return r;
            }
        }
        return null;
    }

    /* Annotations */

    private void renameAnnotationEnums(ClassNode c) {
        renameEnums(c.visibleAnnotations);
        renameEnums(c.invisibleAnnotations);
        for (MethodNode m : c.methods) {
            renameEnums(m.visibleAnnotations);
            renameEnums(m.invisibleAnnotations);
        }
        for (FieldNode f : c.fields) {
            renameEnums(f.visibleAnnotations);
            renameEnums(f.invisibleAnnotations);
        }
    }

    private void renameEnums(List<AnnotationNode> list) {
        if (list == null) {
            return;
        }
        for (AnnotationNode a : list) {
            renameEnumValues(a.values);
        }
    }

    @SuppressWarnings("unchecked")
    private void renameEnumValues(List<Object> values) {
        if (values == null) {
            return;
        }
        for (int i = 1; i < values.size(); i += 2) {
            Object v = values.get(i);
            if (v instanceof String[] e && e.length == 2) {
                String owner = Type.getType(e[0]).getInternalName();
                MemberRule r = fieldRule(owner, e[1], e[0]);
                if (r != null && r.action() == Action.RENAME) {
                    values.set(i, new String[] {e[0], r.newName()});
                    count("annotation enum value renamed");
                }
            } else if (v instanceof AnnotationNode nested) {
                renameEnumValues(nested.values);
            } else if (v instanceof List<?> l) {
                List<Object> copy = new ArrayList<>((List<Object>) l);
                for (int j = 0; j < copy.size(); j++) {
                    Object x = copy.get(j);
                    if (x instanceof String[] e && e.length == 2) {
                        String owner = Type.getType(e[0]).getInternalName();
                        MemberRule r = fieldRule(owner, e[1], e[0]);
                        if (r != null && r.action() == Action.RENAME) {
                            copy.set(j, new String[] {e[0], r.newName()});
                            count("annotation enum value renamed");
                        }
                    } else if (x instanceof AnnotationNode nested) {
                        renameEnumValues(nested.values);
                    }
                }
                values.set(i, copy);
            }
        }
    }

    /* Method bodies */

    private void rewriteMethod(ClassNode c, MethodNode m, Map<String, MethodNode> superBridges) {
        InsnList insns = m.instructions;
        // NEW instructions of types with constructor rules, most recent last (javac nests them strictly)
        Map<String, Deque<TypeInsnNode>> pendingNew = new HashMap<>();
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; ) {
            AbstractInsnNode next = insn.getNext();
            if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && !rules.constructorRules(t.desc).isEmpty()) {
                pendingNew.computeIfAbsent(t.desc, k -> new ArrayDeque<>()).push(t);
            } else if (insn instanceof MethodInsnNode mi) {
                rewriteCall(c, m, mi, pendingNew, superBridges);
            } else if (insn instanceof FieldInsnNode fi) {
                rewriteField(insns, fi);
            } else if (insn instanceof InvokeDynamicInsnNode indy) {
                rewriteIndy(c, indy);
            } else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Handle h) {
                Handle r = rewriteHandle(h);
                if (r != h) {
                    ldc.cst = r;
                }
            }
            insn = next;
        }
    }

    /**
     * A type rename, or a library change, can turn an interface into a class or back (1.20.1 {@code BlockSource} was an
     * interface, the 1.21.1 one is a record; DFU's {@code DataResult} was a class and is an interface now): calls on it
     * get the invoke instruction, and static calls the interface flag, that match the final owner.
     */
    private void fixInvokeKind(MethodInsnNode mi) {
        int op = mi.getOpcode();
        if (op != Opcodes.INVOKEVIRTUAL && op != Opcodes.INVOKEINTERFACE && op != Opcodes.INVOKESTATIC) {
            return;
        }
        String finalOwner = rules.mapType(mi.owner);
        if (finalOwner.startsWith("[") || addon.containsKey(mi.owner)) {
            return;
        }
        Hierarchy.Node n = hierarchy.node(finalOwner);
        if (n == null) {
            return;
        }
        if (op == Opcodes.INVOKESTATIC) {
            if (mi.itf != n.isInterface()) {
                mi.itf = n.isInterface();
                count("invoke kind fixed");
            }
            return;
        }
        if (n.isInterface() && mi.getOpcode() == Opcodes.INVOKEVIRTUAL) {
            mi.setOpcode(Opcodes.INVOKEINTERFACE);
            mi.itf = true;
            count("invoke kind fixed");
        } else if (!n.isInterface() && mi.getOpcode() == Opcodes.INVOKEINTERFACE) {
            mi.setOpcode(Opcodes.INVOKEVIRTUAL);
            mi.itf = false;
            count("invoke kind fixed");
        }
    }

    private void rewriteCall(ClassNode c, MethodNode m, MethodInsnNode mi, Map<String, Deque<TypeInsnNode>> pendingNew,
                             Map<String, MethodNode> superBridges) {
        rewriteCall0(c, m, mi, pendingNew, superBridges);
        fixInvokeKind(mi);
    }

    private void rewriteCall0(ClassNode c, MethodNode m, MethodInsnNode mi, Map<String, Deque<TypeInsnNode>> pendingNew,
                              Map<String, MethodNode> superBridges) {
        if (rewriteUnfinalSuperCall(mi) || rewriteSuperCallRule(mi)) {
            return;
        }
        if (mi.name.equals("<init>")) {
            MemberRule r = constructorRule(mi.owner, mi.desc);
            if (r == null) {
                // a constructor without a rule still ends its own `new` (javac nests them strictly): without this an outer
                // `new` with a rule would take the inner one (new X(..., cond ? new X(y) : null, ...))
                Deque<TypeInsnNode> pending = pendingNew.get(mi.owner);
                if (pending != null && !pending.isEmpty()) {
                    pending.poll();
                }
                adaptSuperConstructor(m, mi);
                return;
            }
            Deque<TypeInsnNode> stack = pendingNew.get(mi.owner);
            TypeInsnNode newInsn = stack == null ? null : stack.poll();
            if (newInsn == null || !(newInsn.getNext() instanceof InsnNode dup) || dup.getOpcode() != Opcodes.DUP) {
                if (!adaptSuperConstructor(m, mi)) {
                    problems.add(c.name + "." + m.name + ": super or this constructor call to " + mi.owner + mi.desc
                            + " has no factory equivalent");
                }
                return;
            }
            m.instructions.remove(dup);
            m.instructions.remove(newInsn);
            mi.setOpcode(Opcodes.INVOKESTATIC);
            mi.owner = r.newOwner();
            mi.name = r.newName();
            mi.desc = r.newDesc() != null ? r.newDesc() : Descriptors.factory(r.owner(), r.desc());
            mi.itf = false;
            count("constructor to factory");
            return;
        }
        if (mi.getOpcode() != Opcodes.INVOKESTATIC && declaredInAddon(mi.owner, mi.name, mi.desc)) {
            return;
        }
        MemberRule r = methodRule(mi.owner, mi.name, mi.desc);
        if (r != null && mi.getOpcode() == Opcodes.INVOKESTATIC && mi.name.equals("values") && mi.desc.startsWith("()[")
                && nextReal(mi) != null && nextReal(mi).getOpcode() == Opcodes.ARRAYLENGTH) {
            // an enum whose values the rule narrows to the 1.20.1 ones: an array sized by values().length (the lookup
            // table of a compiled switch) must keep room for the new constants the game can still pass in
            return;
        }
        if (r == null) {
            if (mi.getOpcode() == Opcodes.INVOKESPECIAL && !mi.owner.equals(c.name)) {
                OverrideRule ov = overrideRule(mi.owner, mi.name, mi.desc);
                if (ov != null) {
                    bridgeSuperCall(c, m, mi, ov, superBridges);
                }
            }
            return;
        }
        if (mi.getOpcode() == Opcodes.INVOKESPECIAL && r.action() == Action.STATIC && !r.superSafe()) {
            OverrideRule ov = overrideRule(mi.owner, mi.name, mi.desc);
            if (ov != null) {
                bridgeSuperCall(c, m, mi, ov, superBridges);
            } else {
                problems.add(c.name + "." + m.name + ": super call to " + mi.owner + "." + mi.name + mi.desc
                        + " changed and has no bridge");
            }
            return;
        }
        switch (r.action()) {
            case RENAME -> {
                if (!r.newOwner().equals(r.owner())) {
                    mi.owner = r.newOwner();
                }
                mi.name = r.newName();
                if (r.newDesc() != null) {
                    mi.desc = r.newDesc();
                }
                count("method renamed");
            }
            case STATIC -> {
                String helperDesc = r.newDesc() != null ? r.newDesc()
                        : mi.getOpcode() == Opcodes.INVOKESTATIC ? mi.desc : Descriptors.withReceiver(r.owner(), mi.desc);
                boolean superCall = mi.getOpcode() == Opcodes.INVOKESPECIAL;
                mi.setOpcode(Opcodes.INVOKESTATIC);
                mi.owner = r.newOwner();
                mi.name = superCall ? r.superName() : r.newName();
                mi.desc = helperDesc;
                mi.itf = false;
                count("call to static helper");
            }
            default -> {
            }
        }
    }

    private void rewriteField(InsnList insns, FieldInsnNode fi) {
        String origOwner = fi.owner, origName = fi.name, origDesc = fi.desc;
        MemberRule r = fieldRule(fi.owner, fi.name, fi.desc);
        if (r != null && r.action() == Action.STATIC) {
            boolean isStatic = fi.getOpcode() == Opcodes.GETSTATIC || fi.getOpcode() == Opcodes.PUTSTATIC;
            boolean get = fi.getOpcode() == Opcodes.GETSTATIC || fi.getOpcode() == Opcodes.GETFIELD;
            String desc = get ? Descriptors.fieldGetter(r.owner(), fi.desc, isStatic) : Descriptors.fieldSetter(r.owner(), fi.desc, isStatic);
            String name = get ? r.newName() : "set" + Character.toUpperCase(r.newName().charAt(0)) + r.newName().substring(1);
            insns.set(fi, new MethodInsnNode(Opcodes.INVOKESTATIC, r.newOwner(), name, desc, false));
            count("field access to static helper");
            return;
        }
        if (r != null) {
            if (!r.newOwner().equals(r.owner())) {
                fi.owner = r.newOwner();
            }
            fi.name = r.newName();
            if (r.newDesc() != null) {
                fi.desc = r.newDesc();
            }
            count("field renamed");
        }
        if (fi.getOpcode() != Opcodes.GETSTATIC || (r != null && !r.newOwner().equals(r.owner()))) {
            // a constant moved to a helper (BuiltInLootTables.EMPTY, Potions.EMPTY) already has the old type
            return;
        }
        if (rules.unwraps(origOwner, origName, origDesc)) {
            // registry constants that became Holders: read the holder and unwrap it to the old value type
            String valueType = Type.getType(origDesc).getInternalName();
            fi.desc = rules.unwrapDesc(origOwner, origDesc);
            InsnList after = new InsnList();
            after.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/core/Holder", "value", "()Ljava/lang/Object;", true));
            after.add(new TypeInsnNode(Opcodes.CHECKCAST, valueType));
            insns.insert(fi, after);
            count("holder constant unwrapped");
            return;
        }
        String[] resolver = rules.resolver(origOwner, origDesc);
        if (resolver != null) {
            // data driven registry entries (enchantments): the constant is a ResourceKey, resolved at use time
            fi.desc = "Lnet/minecraft/resources/ResourceKey;";
            insns.insert(fi, new MethodInsnNode(Opcodes.INVOKESTATIC, resolver[0], resolver[1],
                    "(Lnet/minecraft/resources/ResourceKey;)" + origDesc, false));
            count("registry key constant resolved");
        }
    }

    /** 1.20.1 Mantle packet interfaces, rebuilt by the runtime; Neo Tinkers' own packets implement Neo Mantle's instead */
    private static final java.util.Set<String> LEGACY_PACKET_TYPES = java.util.Set.of(
            "slimeknights/mantle/network/packet/IThreadsafePacket", "slimeknights/mantle/network/packet/ISimplePacket");

    private void rewriteIndy(ClassNode c, InvokeDynamicInsnNode indy) {
        nativePacketHandler(indy);
        samType(indy);
        samReturn(c, indy);
        for (int i = 0; i < indy.bsmArgs.length; i++) {
            if (indy.bsmArgs[i] instanceof Handle h) {
                Handle r = rewriteHandle(h);
                if (r != h) {
                    indy.bsmArgs[i] = r;
                    if (i == 1 && h.getTag() != Opcodes.H_INVOKESTATIC && r.getTag() == Opcodes.H_INVOKESTATIC) {
                        capturedReceiver(c, indy, r);
                    }
                }
            }
        }
    }

    /**
     * A bound method reference whose method became a static helper ({@code config::get} on a {@code DoubleValue}, the helper
     * takes any {@code ConfigValue}): the lambda factory wants the captured receiver of exactly the helper's parameter type,
     * so the reference is built on a generated method taking the captured type that calls the helper.
     */
    private void capturedReceiver(ClassNode c, InvokeDynamicInsnNode indy, Handle helper) {
        if (!indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) {
            return;
        }
        Type[] captured = Type.getMethodType(indy.desc).getArgumentTypes();
        Type[] params = Type.getArgumentTypes(helper.getDesc());
        if (captured.length == 0 || captured.length > params.length) {
            return;
        }
        boolean differs = false;
        for (int i = 0; i < captured.length; i++) {
            if (!captured[i].equals(params[i])) {
                if (captured[i].getSort() < Type.ARRAY || params[i].getSort() < Type.ARRAY) {
                    return;
                }
                differs = true;
            }
        }
        if (!differs) {
            return;
        }
        Type[] args = params.clone();
        System.arraycopy(captured, 0, args, 0, captured.length);
        Type ret = Type.getReturnType(helper.getDesc());
        MethodNode syn = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                "lambda$neotinkersRef$" + (samCounter++), Type.getMethodDescriptor(ret, args), null, null);
        int slot = 0;
        for (Type t : args) {
            syn.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        syn.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper.getOwner(), helper.getName(), helper.getDesc(), helper.isInterface()));
        syn.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        c.methods.add(syn);
        indy.bsmArgs[1] = new Handle(Opcodes.H_INVOKESTATIC, c.name, syn.name, syn.desc, (c.access & Opcodes.ACC_INTERFACE) != 0);
        count("method reference with a captured receiver adapted");
    }

    /**
     * {@code IThreadsafePacket::handle} on one of Neo Tinkers' own packets (an addon registering Tinkers' packet on its own
     * channel): the 1.20.1 interface is a runtime type the native packet does not implement, so the lambda could not be
     * linked. The handler becomes a runtime no-op: the legacy channel sends such packets natively and Neo Tinkers'
     * handles them.
     */
    private void nativePacketHandler(InvokeDynamicInsnNode indy) {
        if (!indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || indy.bsmArgs.length < 3
                || !(indy.bsmArgs[1] instanceof Handle impl) || !(indy.bsmArgs[2] instanceof Type instantiated)) {
            return;
        }
        if (!LEGACY_PACKET_TYPES.contains(impl.getOwner()) || !impl.getName().equals("handle")
                || !impl.getDesc().equals("(Ljava/util/function/Supplier;)V")) {
            return;
        }
        Type[] params = instantiated.getArgumentTypes();
        if (params.length != 2 || params[0].getSort() != Type.OBJECT) {
            return;
        }
        String receiver = params[0].getInternalName();
        if (addon.containsKey(receiver) || hierarchy.node(rules.mapType(receiver)) == null
                || hierarchy.isSubtype(rules.mapType(receiver), rules.mapType(impl.getOwner()))) {
            return;
        }
        indy.bsmArgs[1] = new Handle(Opcodes.H_INVOKESTATIC, "neotinkers/legacy/forge/network/LegacyNativePackets", "handle",
                "(Ljava/lang/Object;Ljava/util/function/Supplier;)V", false);
        count("native packet handler");
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode n) {
        AbstractInsnNode x = n.getNext();
        while (x != null && x.getOpcode() < 0) {
            x = x.getNext();
        }
        return x;
    }

    private int samCounter;

    /** A lambda for a functional interface that changed shape under the same name implements the legacy copy ({@code samtype}). */
    private void samType(InvokeDynamicInsnNode indy) {
        if (!indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || indy.bsmArgs.length < 3
                || !(indy.bsmArgs[0] instanceof Type sam)) {
            return;
        }
        Type indyType = Type.getMethodType(indy.desc);
        if (indyType.getReturnType().getSort() != Type.OBJECT) {
            return;
        }
        String legacy = rules.samType(indyType.getReturnType().getInternalName(), indy.name, sam.getDescriptor());
        if (legacy != null) {
            indy.desc = Type.getMethodDescriptor(Type.getObjectType(legacy), indyType.getArgumentTypes());
            count("lambda implements the 1.20.1 interface");
        }
    }

    /**
     * A lambda or method reference implementing a functional interface whose method now returns another type
     * ({@code PlacementModifierType.codec()} returned a Codec, it returns a MapCodec): a generated method calls the
     * original implementation and converts the result, and the lambda is built on it.
     */
    private void samReturn(ClassNode c, InvokeDynamicInsnNode indy) {
        if (!indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || indy.bsmArgs.length < 3
                || !(indy.bsmArgs[0] instanceof Type sam) || !(indy.bsmArgs[1] instanceof Handle impl) || !(indy.bsmArgs[2] instanceof Type inst)) {
            return;
        }
        Type indyType = Type.getMethodType(indy.desc);
        if (indyType.getReturnType().getSort() != Type.OBJECT) {
            return;
        }
        String[] rule = rules.samReturn(indyType.getReturnType().getInternalName(), indy.name, sam.getDescriptor());
        if (rule == null || impl.getTag() == Opcodes.H_INVOKESPECIAL && !impl.getOwner().equals(c.name)) {
            return;
        }
        Type newReturn = Type.getReturnType(rule[0]);
        Type[] captured = indyType.getArgumentTypes();
        Type[] samArgs = inst.getArgumentTypes();
        StringBuilder desc = new StringBuilder("(");
        for (Type t : captured) {
            desc.append(t.getDescriptor());
        }
        for (Type t : samArgs) {
            desc.append(t.getDescriptor());
        }
        desc.append(')').append(newReturn.getDescriptor());
        MethodNode syn = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                "lambda$neotinkersSam$" + (samCounter++), desc.toString(), null, null);
        InsnList code = syn.instructions;
        Type implReturn;
        if (impl.getTag() == Opcodes.H_NEWINVOKESPECIAL) {
            code.add(new TypeInsnNode(Opcodes.NEW, impl.getOwner()));
            code.add(new InsnNode(Opcodes.DUP));
            implReturn = Type.getObjectType(impl.getOwner());
        } else {
            implReturn = Type.getReturnType(impl.getDesc());
        }
        int slot = 0;
        for (Type t : captured) {
            code.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        for (Type t : samArgs) {
            code.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        int op = switch (impl.getTag()) {
            case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
            case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
            case Opcodes.H_NEWINVOKESPECIAL -> Opcodes.INVOKESPECIAL;
            default -> Opcodes.INVOKEVIRTUAL;
        };
        code.add(new MethodInsnNode(op, impl.getOwner(), impl.getName(), impl.getDesc(), impl.isInterface()));
        String convDesc = "(Lcom/mojang/serialization/Codec;)" + newReturn.getDescriptor();
        if (!implReturn.getDescriptor().equals("Lcom/mojang/serialization/Codec;")) {
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, "com/mojang/serialization/Codec"));
        }
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rule[1], rule[2], convDesc, false));
        code.add(new InsnNode(Opcodes.ARETURN));
        c.methods.add(syn);
        boolean itf = (c.access & Opcodes.ACC_INTERFACE) != 0;
        indy.bsmArgs[0] = Type.getMethodType(rule[0]);
        indy.bsmArgs[1] = new Handle(Opcodes.H_INVOKESTATIC, c.name, syn.name, syn.desc, itf);
        indy.bsmArgs[2] = Type.getMethodType(newReturn, samArgs);
        count("lambda with a changed return type adapted");
    }

    /** Method references and lambdas: the implementation handle follows the same rules as a call. */
    private Handle rewriteHandle(Handle h) {
        switch (h.getTag()) {
            case Opcodes.H_NEWINVOKESPECIAL -> {
                MemberRule r = constructorRule(h.getOwner(), h.getDesc());
                if (r != null) {
                    count("constructor reference to factory");
                    return new Handle(Opcodes.H_INVOKESTATIC, r.newOwner(), r.newName(), Descriptors.factory(r.owner(), r.desc()), false);
                }
            }
            case Opcodes.H_INVOKEVIRTUAL, Opcodes.H_INVOKEINTERFACE, Opcodes.H_INVOKESTATIC -> {
                MemberRule r = methodRule(h.getOwner(), h.getName(), h.getDesc());
                if (r != null) {
                    if (r.action() == Action.RENAME) {
                        count("method reference renamed");
                        return new Handle(h.getTag(), r.newOwner().equals(r.owner()) ? h.getOwner() : r.newOwner(), r.newName(),
                                r.newDesc() != null ? r.newDesc() : h.getDesc(), h.isInterface());
                    }
                    if (r.action() == Action.STATIC) {
                        count("method reference to static helper");
                        String desc = r.newDesc() != null ? r.newDesc()
                                : h.getTag() == Opcodes.H_INVOKESTATIC ? h.getDesc() : Descriptors.withReceiver(r.owner(), h.getDesc());
                        return new Handle(Opcodes.H_INVOKESTATIC, r.newOwner(), r.newName(), desc, false);
                    }
                }
            }
            case Opcodes.H_GETFIELD, Opcodes.H_GETSTATIC -> {
                MemberRule r = fieldRule(h.getOwner(), h.getName(), h.getDesc());
                if (r != null && r.action() == Action.RENAME) {
                    count("field reference renamed");
                    return new Handle(h.getTag(), h.getOwner(), r.newName(), r.newDesc() != null ? r.newDesc() : h.getDesc(), h.isInterface());
                }
            }
            default -> {
            }
        }
        return h;
    }

    /** The stack operations of a superctor rule, turning the old constructor arguments into the new ones. */
    static InsnList superCtorOps(LegacyRules.SuperCtorRule sr) {
        InsnList before = new InsnList();
        for (String op : sr.ops()) {
            if (op.equals("swap")) {
                before.add(new InsnNode(Opcodes.SWAP));
            } else if (op.equals("dup")) {
                before.add(new InsnNode(Opcodes.DUP));
            } else if (op.equals("dup2")) {
                before.add(new InsnNode(Opcodes.DUP2));
            } else if (op.equals("pop")) {
                before.add(new InsnNode(Opcodes.POP));
            } else if (op.startsWith("conv:")) {
                String[] parts = op.substring(5).split(":", 2);
                int dot = parts[0].lastIndexOf('.');
                before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, parts[0].substring(0, dot), parts[0].substring(dot + 1), parts[1], false));
            } else {
                throw new IllegalStateException("unknown superctor op " + op + " (line " + sr.line() + ")");
            }
        }
        return before;
    }

    /** Applies a superctor rule to a super/this constructor call; false when there is none. */
    private boolean adaptSuperConstructor(MethodNode m, MethodInsnNode mi) {
        LegacyRules.SuperCtorRule sr = rules.superCtorRule(mi.owner, mi.desc);
        if (sr == null) {
            return false;
        }
        m.instructions.insertBefore(mi, superCtorOps(sr));
        mi.desc = sr.newDesc();
        count("super constructor adapted");
        return true;
    }

    /* Bridges */

    /**
     * {@code super.oldMethod(args)} where the member changed: calls go through a private bridge that converts the
     * arguments the way the override rule describes and does the super call with the new descriptor.
     */
    private void bridgeSuperCall(ClassNode c, MethodNode m, MethodInsnNode mi, OverrideRule ov, Map<String, MethodNode> superBridges) {
        String bridgeName = "legacy$super$" + ov.name() + "$" + Integer.toHexString((mi.owner + ov.oldDesc()).hashCode());
        String key = bridgeName + ov.oldDesc();
        if (!superBridges.containsKey(key)) {
            MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, bridgeName, ov.oldDesc(), null, null);
            // the new member is reached with the new descriptor; old args are converted to new ones by inverse rules
            // only identity mappings can be inverted here, so a super bridge needs a rule whose args are all plain
            Type[] oldArgs = Type.getArgumentTypes(ov.oldDesc());
            Type[] newArgs = Type.getArgumentTypes(ov.newDesc());
            int[] oldIndexForNew = new int[newArgs.length];
            java.util.Arrays.fill(oldIndexForNew, -1);
            for (int i = 0; i < ov.args().size(); i++) {
                ArgSource a = ov.args().get(i);
                if (a.newIndex() >= 0 && a.convOwner() == null) {
                    oldIndexForNew[a.newIndex()] = i;
                }
            }
            InsnList code = b.instructions;
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int[] slots = slots(oldArgs, 1);
            for (int j = 0; j < newArgs.length; j++) {
                ArgSource src = ov.superArgs() == null ? null : ov.superArgs().get(j);
                if (src != null && src.isThis()) {
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, src.convOwner(), src.convName(), "(Ljava/lang/Object;)" + newArgs[j].getDescriptor(), false));
                } else if (src != null && src.newIndex() >= 0) {
                    // superargs indices refer to the OLD arguments
                    code.add(new VarInsnNode(oldArgs[src.newIndex()].getOpcode(Opcodes.ILOAD), slots[src.newIndex()]));
                    if (src.convOwner() != null) {
                        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, src.convOwner(), src.convName(),
                                "(" + oldArgs[src.newIndex()].getDescriptor() + ")" + newArgs[j].getDescriptor(), false));
                    }
                } else if (src != null && src.convOwner() != null) {
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, src.convOwner(), src.convName(), "()" + newArgs[j].getDescriptor(), false));
                } else if (src == null && oldIndexForNew[j] >= 0) {
                    int oi = oldIndexForNew[j];
                    code.add(new VarInsnNode(oldArgs[oi].getOpcode(Opcodes.ILOAD), slots[oi]));
                } else {
                    // a new argument with no source: pass the default for its type
                    code.add(defaultValue(newArgs[j]));
                    count("super bridge default argument");
                }
            }
            code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, mi.owner, ov.newName(), ov.newDesc(), mi.itf));
            Type oldRet = Type.getReturnType(ov.oldDesc());
            Type newRet = Type.getReturnType(ov.newDesc());
            if (ov.superRetOwner() != null && oldRet.getSort() != Type.VOID) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ov.superRetOwner(), ov.superRetName(),
                        "(" + newRet.getDescriptor() + ")" + oldRet.getDescriptor(), false));
                code.add(new InsnNode(oldRet.getOpcode(Opcodes.IRETURN)));
            } else if (oldRet.getSort() == Type.VOID) {
                if (newRet.getSize() == 1) {
                    code.add(new InsnNode(Opcodes.POP));
                } else if (newRet.getSize() == 2) {
                    code.add(new InsnNode(Opcodes.POP2));
                }
                code.add(new InsnNode(Opcodes.RETURN));
            } else {
                code.add(new InsnNode(oldRet.getOpcode(Opcodes.IRETURN)));
            }
            superBridges.put(key, b);
            count("super call bridge");
        }
        mi.setOpcode(Opcodes.INVOKESPECIAL);
        mi.owner = c.name;
        mi.name = bridgeName;
        mi.desc = ov.oldDesc();
        mi.itf = (c.access & Opcodes.ACC_INTERFACE) != 0;
    }

    /**
     * Super call to a method 1.21.1 made final ({@code unfinal} rule, such as {@code AbstractWidget.render}): when an addon
     * class above the call's owner overrides it, the call goes to that override under its new name; otherwise it reaches
     * the game's method, which is the rule's helper (it runs the final method without handing back to the override).
     */
    private boolean rewriteUnfinalSuperCall(MethodInsnNode mi) {
        if (mi.getOpcode() != Opcodes.INVOKESPECIAL || mi.name.startsWith("<") || rules.unfinalRules().isEmpty()) {
            return false;
        }
        for (String[] r : rules.unfinalRules()) {
            if (!mi.desc.equals(r[2]) || !(mi.name.equals(r[1]) || mi.name.equals(r[4]))
                    || !hierarchy.isSubtype(rules.mapType(mi.owner), rules.mapType(r[0]))) {
                continue;
            }
            boolean addonOverride = false;
            for (String x = mi.owner; x != null; ) {
                ClassNode n = addon.get(x);
                if (n == null) {
                    break;
                }
                if (hasMethod(n, r[1], r[2]) || hasMethod(n, r[4], r[2])) {
                    addonOverride = true;
                    break;
                }
                x = n.superName;
            }
            if (addonOverride) {
                mi.name = r[4];
            } else {
                mi.setOpcode(Opcodes.INVOKESTATIC);
                mi.owner = r[5];
                mi.name = r[6];
                mi.desc = "(L" + r[0] + ";" + mi.desc.substring(1);
                mi.itf = false;
            }
            count("super call to a final method redirected");
            return true;
        }
        return false;
    }

    /**
     * Super call reaching a game method whose 1.21.1 body does more than the 1.20.1 one ({@code supercall} rule, such as
     * {@code Screen.render}, which draws the blurred background first now): it calls the rule's helper with the 1.20.1
     * behaviour. Calls that an addon class or a game subclass in between overrides are left alone.
     */
    private boolean rewriteSuperCallRule(MethodInsnNode mi) {
        if (mi.getOpcode() != Opcodes.INVOKESPECIAL || mi.name.startsWith("<") || rules.superCallRules().isEmpty()) {
            return false;
        }
        for (String[] r : rules.superCallRules()) {
            if (!mi.name.equals(r[1]) || !mi.desc.equals(r[2]) || !superCallReaches(mi.owner, r[0], r[1], r[2])) {
                continue;
            }
            mi.setOpcode(Opcodes.INVOKESTATIC);
            mi.owner = r[3];
            mi.name = r[4];
            mi.desc = "(L" + r[0] + ";" + mi.desc.substring(1);
            mi.itf = false;
            count("super call adapted");
            return true;
        }
        return false;
    }

    /** True when a super call on {@code owner} (old name) lands on {@code target}'s own method. */
    private boolean superCallReaches(String owner, String target, String name, String desc) {
        String finalTarget = rules.mapType(target);
        java.util.Set<String> seen = new java.util.HashSet<>();
        String x = owner;
        while (x != null && seen.add(x)) {
            ClassNode n = addon.get(x);
            if (n != null) {
                if (hasMethod(n, name, desc)) {
                    return false;
                }
                x = n.superName;
                continue;
            }
            String mapped = rules.mapType(x);
            if (mapped.equals(finalTarget)) {
                return true;
            }
            if (declaresMethod.test(mapped, name + desc)) {
                return false;
            }
            Hierarchy.Node node = hierarchy.node(mapped);
            x = node == null ? null : node.superName();
        }
        return false;
    }

    /**
     * An addon override of a method 1.21.1 made final would stop the class from loading: it is renamed to the rule's
     * interface method and the class implements that interface, which the runtime calls from the final method.
     */
    private void renameFinalOverrides(ClassNode c) {
        if (rules.unfinalRules().isEmpty() || (c.access & Opcodes.ACC_INTERFACE) != 0 || !mixinTargets(c).isEmpty()) {
            return;
        }
        String self = rules.mapType(c.name);
        for (String[] r : rules.unfinalRules()) {
            String owner = rules.mapType(r[0]);
            if (self.equals(owner) || !hierarchy.isSubtype(self, owner)) {
                continue;
            }
            for (MethodNode m : c.methods) {
                if (m.name.equals(r[1]) && m.desc.equals(r[2]) && (m.access & Opcodes.ACC_STATIC) == 0) {
                    m.name = r[4];
                    m.access = (m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL)) | Opcodes.ACC_PUBLIC;
                    if (!c.interfaces.contains(r[3])) {
                        c.interfaces.add(r[3]);
                    }
                    count("override of a final method renamed");
                }
            }
        }
    }

    /** For each addon override of an old signature, add the new signature as a bridge to it. */
    private void addOverrideBridges(ClassNode c) {
        if (!rules.hasOverrides()) {
            return;
        }
        List<String> mixinTargets = mixinTargets(c);
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : c.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0 || m.name.startsWith("<")) {
                continue;
            }
            boolean overwrite = !mixinTargets.isEmpty() && (hasAnnotation(m.visibleAnnotations, OVERWRITE) || hasAnnotation(m.invisibleAnnotations, OVERWRITE));
            for (OverrideRule ov : rules.overrideRules(m.name + m.desc)) {
                String finalOwner = rules.mapType(ov.owner());
                if (overwrite) {
                    // an @Overwrite in a mixin overrides the hook in the target class: bridge it in the mixin
                    String target = null;
                    for (String t : mixinTargets) {
                        if (hierarchy.isSubtype(rules.mapType(t), finalOwner) && !rules.mapType(t).equals(finalOwner)) {
                            target = rules.mapType(t);
                            break;
                        }
                    }
                    if (target == null || hasMethod(c, ov.newName(), ov.newDesc()) || hasMethod(added, ov.newName(), ov.newDesc())) {
                        continue;
                    }
                    MethodNode b = overrideBridge(c, m, ov);
                    // Mixin merges synthetic methods differently; the bridge is a normal method, an @Overwrite only
                    // when the target class declares the new hook itself (otherwise it is added and overrides)
                    b.access &= ~Opcodes.ACC_SYNTHETIC;
                    if (declaresMethod.test(target, ov.newName() + ov.newDesc())) {
                        b.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(OVERWRITE)));
                    }
                    added.add(b);
                    // the old hook no longer exists in the target: keep the method as a plain added method
                    removeAnnotation(m, OVERWRITE);
                    count("mixin overwrite bridged");
                    continue;
                }
                if (!hierarchy.isSubtype(rules.mapType(c.name), finalOwner) || rules.mapType(c.name).equals(finalOwner)) {
                    continue;
                }
                if (hasMethod(c, ov.newName(), ov.newDesc()) || hasMethod(added, ov.newName(), ov.newDesc())) {
                    continue;
                }
                added.add(overrideBridge(c, m, ov));
                count("override bridge");
            }
        }
        c.methods.addAll(added);
    }

    /** Target classes of a mixin (names as the addon has them), empty for other classes. */
    static List<String> mixinTargets(ClassNode c) {
        List<String> out = new ArrayList<>();
        for (List<AnnotationNode> list : java.util.Arrays.asList(c.visibleAnnotations, c.invisibleAnnotations)) {
            if (list == null) {
                continue;
            }
            for (AnnotationNode a : list) {
                if (!a.desc.equals(MIXIN) || a.values == null) {
                    continue;
                }
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object v = a.values.get(i + 1);
                    if (v instanceof List<?> l) {
                        for (Object o : l) {
                            if (o instanceof Type t) {
                                out.add(t.getInternalName());
                            } else if (o instanceof String s && "targets".equals(a.values.get(i))) {
                                out.add(s.replace('.', '/'));
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void removeAnnotation(MethodNode m, String desc) {
        if (m.visibleAnnotations != null) {
            m.visibleAnnotations.removeIf(a -> a.desc.equals(desc));
        }
        if (m.invisibleAnnotations != null) {
            m.invisibleAnnotations.removeIf(a -> a.desc.equals(desc));
        }
    }

    private MethodNode overrideBridge(ClassNode c, MethodNode old, OverrideRule ov) {
        int access = (old.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_SYNTHETIC;
        MethodNode b = new MethodNode(access, ov.newName(), ov.newDesc(), null, null);
        Type[] newArgs = Type.getArgumentTypes(ov.newDesc());
        Type[] oldArgs = Type.getArgumentTypes(ov.oldDesc());
        int[] slots = slots(newArgs, 1);
        InsnList code = b.instructions;
        for (ArgSource p : ov.pre()) {
            // stash context the old method has no parameter for (registry provider, entity data builder...)
            code.add(new VarInsnNode(newArgs[p.newIndex()].getOpcode(Opcodes.ILOAD), slots[p.newIndex()]));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, p.convOwner(), p.convName(), "(" + newArgs[p.newIndex()].getDescriptor() + ")V", false));
        }
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 0; i < ov.args().size(); i++) {
            ArgSource a = ov.args().get(i);
            if (a.isThis()) {
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, a.convOwner(), a.convName(), "(Ljava/lang/Object;)" + oldArgs[i].getDescriptor(), false));
            } else if (a.newIndex() >= 0) {
                code.add(new VarInsnNode(newArgs[a.newIndex()].getOpcode(Opcodes.ILOAD), slots[a.newIndex()]));
                if (a.convOwner() != null) {
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, a.convOwner(), a.convName(),
                            "(" + newArgs[a.newIndex()].getDescriptor() + ")" + oldArgs[i].getDescriptor(), false));
                }
            } else if (a.convOwner() != null) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, a.convOwner(), a.convName(), "()" + oldArgs[i].getDescriptor(), false));
            } else {
                code.add(defaultValue(oldArgs[i]));
            }
        }
        boolean itf = (c.access & Opcodes.ACC_INTERFACE) != 0;
        code.add(new MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, c.name, old.name, old.desc, itf));
        Type oldRet = Type.getReturnType(ov.oldDesc());
        Type newRet = Type.getReturnType(ov.newDesc());
        if ("$".equals(ov.retOwner())) {
            int i = Integer.parseInt(ov.retName());
            code.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
        } else if (ov.retOwner() != null) {
            String convDesc = oldRet.getSort() == Type.VOID ? "()" + newRet.getDescriptor() : "(" + oldRet.getDescriptor() + ")" + newRet.getDescriptor();
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ov.retOwner(), ov.retName(), convDesc, false));
        } else if (oldRet.getSort() != Type.VOID && newRet.getSort() == Type.VOID) {
            code.add(new InsnNode(oldRet.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        }
        code.add(new InsnNode(newRet.getOpcode(Opcodes.IRETURN)));
        return b;
    }

    /**
     * Forge 47 mods may take the loading context as their only constructor argument; NeoForge would not call that,
     * so a no-argument constructor that passes the legacy context is added.
     */
    private void adaptModConstructor(ClassNode c) {
        if (!hasAnnotation(c.visibleAnnotations, FORGE_MOD) && !hasAnnotation(c.invisibleAnnotations, FORGE_MOD)) {
            return;
        }
        String ctxDesc = "(L" + FORGE_CONTEXT + ";)V";
        if (hasMethod(c, "<init>", "()V") || !hasMethod(c, "<init>", ctxDesc)) {
            return;
        }
        // NeoForge wants exactly one public constructor: the context taking one becomes private
        for (MethodNode m : c.methods) {
            if (m.name.equals("<init>") && m.desc.equals(ctxDesc)) {
                m.access = (m.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;
            }
        }
        MethodNode ctor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        ctor.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FORGE_CONTEXT, "get", "()L" + FORGE_CONTEXT + ";", false));
        ctor.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.name, "<init>", ctxDesc, false));
        ctor.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(ctor);
        count("mod constructor adapted");
    }

    /**
     * Overrides of consumer hooks ({@code initializeClient}) that may accept more than once: Forge kept the last value,
     * NeoForge throws on the second. The override is renamed and a wrapper runs it against a collector.
     */
    private void collectConsumerHooks(ClassNode c) {
        if ((c.access & Opcodes.ACC_INTERFACE) != 0) {
            return;
        }
        for (String[] hook : rules.collectHooks()) {
            MethodNode m = null;
            for (MethodNode x : c.methods) {
                if (x.name.equals(hook[1]) && x.desc.equals(hook[2]) && (x.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) {
                    m = x;
                }
            }
            if (m == null || !hierarchy.isSubtype(rules.mapType(c.name), rules.mapType(hook[0]))) {
                continue;
            }
            String legacyName = "neotinkers$" + m.name;
            m.name = legacyName;
            m.access = (m.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;
            MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC, hook[1], hook[2], null, null);
            InsnList code = w.instructions;
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "neotinkers/legacy/mc/LegacyClient", "collector", "()Ljava/util/function/Consumer;", false));
            code.add(new VarInsnNode(Opcodes.ASTORE, 2));
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new VarInsnNode(Opcodes.ALOAD, 2));
            code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.name, legacyName, hook[2], false));
            code.add(new VarInsnNode(Opcodes.ALOAD, 2));
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "neotinkers/legacy/mc/LegacyClient", "flush", "(Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V", false));
            code.add(new InsnNode(Opcodes.RETURN));
            c.methods.add(w);
            count("consumer hook made last value wins");
        }
    }

    /**
     * A listener whose event class does not exist (an event of another mod that is not installed, or of a Forge library
     * the addon bundled) can never be called, but registering its class fails with NoClassDefFoundError (the event bus
     * reads every method signature of the class). Such methods are removed.
     */
    private void dropListenersOfMissingEvents(ClassNode c) {
        for (MethodNode m : new ArrayList<>(c.methods)) {
            if (!hasAnnotation(m.visibleAnnotations, FORGE_SUBSCRIBE_EVENT) && !hasAnnotation(m.invisibleAnnotations, FORGE_SUBSCRIBE_EVENT)) {
                continue;
            }
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length != 1 || args[0].getSort() != Type.OBJECT) {
                continue;
            }
            String event = args[0].getInternalName();
            if (addon.containsKey(event) || hierarchy.node(rules.mapType(event)) != null) {
                continue;
            }
            c.methods.remove(m);
            count("listener for a missing event dropped");
        }
    }

    /** {@code bridgetype} rules: the old type in the descriptors of generic bridge methods becomes the new type */
    private void retypeGenericBridges(ClassNode c) {
        for (String[] r : rules.bridgeTypes()) {
            String self = rules.mapType(c.name);
            String owner = rules.mapType(r[0]);
            if (self.equals(owner) || !hierarchy.isSubtype(self, owner)) {
                continue;
            }
            String from = "L" + r[1] + ";";
            String to = "L" + r[2] + ";";
            for (MethodNode m : c.methods) {
                if ((m.access & Opcodes.ACC_BRIDGE) != 0 && m.desc.contains(from)) {
                    m.desc = m.desc.replace(from, to);
                    m.signature = null;
                    count("generic bridge retyped");
                }
            }
        }
    }

    /**
     * Methods 1.21.1 made abstract (AbstractArrow.getDefaultPickupItem...): a concrete addon class that neither declares
     * one nor inherits one from an addon or game superclass gets a method calling the rule's helper with this.
     */
    private void implementMissing(ClassNode c) {
        if ((c.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) != 0 || rules.implementRules().isEmpty()) {
            return;
        }
        for (String[] r : rules.implementRules()) {
            String owner = rules.mapType(r[0]);
            String self = rules.mapType(c.name);
            if (self.equals(owner) || !hierarchy.isSubtype(self, owner) || inheritsMethod(c, owner, r[1], r[2])) {
                continue;
            }
            if (r[5] != null && !hasMethod(c, r[5], r[6])) {
                continue;
            }
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, r[1], r[2], null, null);
            Type[] args = Type.getArgumentTypes(r[2]);
            Type ret = Type.getReturnType(r[2]);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int slot = 1;
            StringBuilder helperDesc = new StringBuilder("(L").append(r[0]).append(';');
            for (Type a : args) {
                m.instructions.add(new VarInsnNode(a.getOpcode(Opcodes.ILOAD), slot));
                slot += a.getSize();
                helperDesc.append(a.getDescriptor());
            }
            helperDesc.append(')').append(ret.getDescriptor());
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, r[3], r[4], r.length > 7 && r[7] != null ? r[7] : helperDesc.toString(), false));
            m.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
            c.methods.add(m);
            count("missing method implemented");
        }
    }

    /** True when the class or a superclass below {@code owner} (addon or game) declares the method. */
    private boolean inheritsMethod(ClassNode c, String owner, String name, String desc) {
        if (hasMethod(c, name, desc)) {
            return true;
        }
        String sup = c.superName;
        while (sup != null) {
            String mapped = rules.mapType(sup);
            if (mapped.equals(owner)) {
                return false;
            }
            ClassNode a = addon.get(sup);
            if (a != null) {
                if (hasMethod(a, name, desc)) {
                    return true;
                }
                sup = a.superName;
                continue;
            }
            if (declaresMethod.test(mapped, name + desc)) {
                return true;
            }
            Hierarchy.Node n = hierarchy.node(mapped);
            sup = n == null ? null : n.superName();
        }
        return false;
    }

    /** Interfaces the class implements directly that have a runtime adapter (1.20.1 recipe serializers...). */
    private void swapInterfaces(ClassNode c) {
        if (c.interfaces == null || (c.access & Opcodes.ACC_INTERFACE) != 0) {
            return;
        }
        for (int i = 0; i < c.interfaces.size(); i++) {
            String swap = rules.implementsSwap(c.interfaces.get(i));
            if (swap != null) {
                c.interfaces.set(i, swap);
                count("interface swapped for its adapter");
            }
        }
    }

    static final String FORGE_CONFIG_EVENT = "net/minecraftforge/fml/event/config/ModConfigEvent";

    /**
     * Forge fired {@code ModConfigEvent.Unloading} while the config values could still be read; NeoForge empties the config
     * first. A listener for every config event (the 1.20.1 MDK template reads all its values in one) then throws "Cannot get
     * config value before config is loaded" when the world closes, which stops the server with an error. Listeners for
     * all config events skip the unloading one: they only re-read values that are about to go away.
     */
    private void skipConfigUnloading(ClassNode c) {
        String desc = "(L" + FORGE_CONFIG_EVENT + ";)V";
        for (MethodNode m : c.methods) {
            if (!m.desc.equals(desc) || m.instructions == null || m.instructions.size() == 0 || (m.access & Opcodes.ACC_ABSTRACT) != 0) {
                continue;
            }
            InsnList guard = new InsnList();
            LabelNode go = new LabelNode();
            guard.add(new VarInsnNode(Opcodes.ALOAD, (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1));
            guard.add(new TypeInsnNode(Opcodes.INSTANCEOF, FORGE_CONFIG_EVENT + "$Unloading"));
            guard.add(new JumpInsnNode(Opcodes.IFEQ, go));
            guard.add(new InsnNode(Opcodes.RETURN));
            guard.add(go);
            m.instructions.insert(guard);
            count("config listener skips unloading");
        }
    }

    /**
     * Forge ignored {@code @Mod.EventBusSubscriber} on a class without static {@code @SubscribeEvent} methods; NeoForge
     * refuses to load the mod. The annotation is dropped from such classes.
     */
    private void dropEmptySubscriber(ClassNode c) {
        if (!hasAnnotation(c.visibleAnnotations, FORGE_SUBSCRIBER) && !hasAnnotation(c.invisibleAnnotations, FORGE_SUBSCRIBER)) {
            return;
        }
        for (MethodNode m : c.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0 && (hasAnnotation(m.visibleAnnotations, FORGE_SUBSCRIBE_EVENT)
                    || hasAnnotation(m.invisibleAnnotations, FORGE_SUBSCRIBE_EVENT))) {
                return;
            }
        }
        if (c.visibleAnnotations != null) {
            c.visibleAnnotations.removeIf(a -> a.desc.equals(FORGE_SUBSCRIBER));
        }
        if (c.invisibleAnnotations != null) {
            c.invisibleAnnotations.removeIf(a -> a.desc.equals(FORGE_SUBSCRIBER));
        }
        count("empty event subscriber annotation dropped");
    }

    /* Helpers */

    private static boolean hasAnnotation(List<AnnotationNode> list, String desc) {
        if (list != null) {
            for (AnnotationNode a : list) {
                if (a.desc.equals(desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasMethod(ClassNode c, String name, String desc) {
        return hasMethod(c.methods, name, desc);
    }

    private static boolean hasMethod(List<MethodNode> methods, String name, String desc) {
        for (MethodNode m : methods) {
            if (m.name.equals(name) && m.desc.equals(desc)) {
                return true;
            }
        }
        return false;
    }

    private static int[] slots(Type[] args, int first) {
        int[] s = new int[args.length];
        int slot = first;
        for (int i = 0; i < args.length; i++) {
            s[i] = slot;
            slot += args[i].getSize();
        }
        return s;
    }

    static AbstractInsnNode defaultValue(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> new InsnNode(Opcodes.ICONST_0);
            case Type.LONG -> new InsnNode(Opcodes.LCONST_0);
            case Type.FLOAT -> new InsnNode(Opcodes.FCONST_0);
            case Type.DOUBLE -> new InsnNode(Opcodes.DCONST_0);
            default -> new InsnNode(Opcodes.ACONST_NULL);
        };
    }
}
