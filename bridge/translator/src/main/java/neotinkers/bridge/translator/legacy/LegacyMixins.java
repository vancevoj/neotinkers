package neotinkers.bridge.translator.legacy;

import neotinkers.bridge.translator.legacy.LegacyRules.Action;
import neotinkers.bridge.translator.legacy.LegacyRules.ArgSource;
import neotinkers.bridge.translator.legacy.LegacyRules.MemberRule;
import neotinkers.bridge.translator.legacy.LegacyRules.OverrideRule;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mixins of a legacy addon, rewritten before the type renames (names as the addon has them):
 * <ul>
 *   <li>method selectors and {@code @At} targets follow the member rename rules, in the refmap and in the annotation;</li>
 *   <li>an {@code @Inject} into a hook whose signature changed (an {@code override} rule) is retargeted to the new hook,
 *       with a bridge handler that converts the arguments the old handler captured;</li>
 *   <li>an {@code @Inject} that only takes the callback info is retargeted to the one method of that name and return
 *       type when its old signature is gone (a Tinkers class that now overrides the stack aware variant);</li>
 *   <li>{@code @Shadow} members follow the rename rules, with their uses in the mixin;</li>
 *   <li>types written as text in mixin annotations ({@code Lnet/minecraftforge/...;}) get the type renames.</li>
 * </ul>
 * Whatever still does not resolve is reported by the mixin verification after translation.
 */
final class LegacyMixins {
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final Set<String> INJECTORS = Set.of("Inject", "Redirect", "ModifyVariable", "ModifyArg", "ModifyArgs",
            "ModifyConstant", "WrapOperation", "WrapWithCondition", "ModifyExpressionValue", "ModifyReturnValue",
            "ModifyReceiver", "WrapMethod");
    private static final Pattern TYPE_IN_STRING = Pattern.compile("L([A-Za-z_$][\\w$]*(?:/[\\w$]+)+);");

    private final LegacyRules rules;
    private final Hierarchy hierarchy;
    /** Whether a class outside the addon (final name) declares a method (name + final descriptor). */
    private final BiPredicate<String, String> declares;
    /** All method names and descriptors (final) a class outside the addon declares, for the retarget fallback. */
    private final Function<String, List<String>> methodsOf;
    /** Refmap entries by mixin class: key in the annotation to selector. Updated in place. */
    private final Map<String, Map<String, String>> refmap;
    private final Map<String, Integer> counts;

    LegacyMixins(LegacyRules rules, Hierarchy hierarchy, BiPredicate<String, String> declares, Function<String, List<String>> methodsOf,
                 Map<String, Map<String, String>> refmap, Map<String, Integer> counts) {
        this.rules = rules;
        this.hierarchy = hierarchy;
        this.declares = declares;
        this.methodsOf = methodsOf;
        this.refmap = refmap;
        this.counts = counts;
    }

    static boolean isMixin(ClassNode c) {
        return has(c.visibleAnnotations, MIXIN) || has(c.invisibleAnnotations, MIXIN);
    }

    /** Rewrites one mixin class; returns true when something changed. */
    boolean rewrite(ClassNode c) {
        List<String> targets = LegacyRewriter.mixinTargets(c);
        if (targets.isEmpty()) {
            return false;
        }
        String target = targets.get(0);
        boolean changed = mapTargetNames(c);
        changed |= dropMissingInterfaces(c);
        String moved = moveTarget(c, target);
        if (moved != null) {
            target = moved;
            changed = true;
        }
        List<MethodNode> bridges = new ArrayList<>();
        for (MethodNode m : new ArrayList<>(c.methods)) {
            for (AnnotationNode a : all(m.visibleAnnotations, m.invisibleAnnotations)) {
                String simple = simpleName(a.desc);
                if (!a.desc.startsWith("Lorg/spongepowered/") && !a.desc.startsWith("Lcom/llamalad7/")) {
                    continue;
                }
                if (INJECTORS.contains(simple)) {
                    changed |= injector(c, m, a, target, bridges);
                }
                if (a.desc.equals(SHADOW)) {
                    changed |= shadowMethod(c, m, target);
                }
            }
        }
        for (FieldNode f : c.fields) {
            if (has(f.visibleAnnotations, SHADOW) || has(f.invisibleAnnotations, SHADOW)) {
                changed |= shadowField(c, f, target);
            }
        }
        changed |= dropStaleShadows(c, target);
        changed |= enumConstants(c, target);
        c.methods.addAll(bridges);
        // types written as text in the mixin annotations
        for (MethodNode m : c.methods) {
            for (AnnotationNode a : all(m.visibleAnnotations, m.invisibleAnnotations)) {
                changed |= mapAnnotationTypes(a);
            }
        }
        for (FieldNode f : c.fields) {
            for (AnnotationNode a : all(f.visibleAnnotations, f.invisibleAnnotations)) {
                changed |= mapAnnotationTypes(a);
            }
        }
        return changed;
    }

    /* Injectors */

    private boolean injector(ClassNode c, MethodNode handler, AnnotationNode a, String target, List<MethodNode> bridges) {
        boolean changed = false;
        List<Object> methods = listValue(a, "method");
        List<Selector> origins = new ArrayList<>();
        if (methods != null) {
            for (int i = 0; i < methods.size(); i++) {
                if (!(methods.get(i) instanceof String raw)) {
                    continue;
                }
                Map<String, String> rm = refmap.get(c.name);
                String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
                Selector sel = Selector.parse(resolved);
                if (sel == null || sel.name.isEmpty() || sel.name.endsWith("*")) {
                    continue;
                }
                String owner = sel.owner != null ? sel.owner : target;
                origins.add(new Selector(owner, sel.name, sel.desc));
                if (rules.isDroppedInjection(owner, sel.name)) {
                    // the method is gone in 1.21.1 and a rule says the feature may be lost: the handler stays unused
                    if (handler.visibleAnnotations != null) {
                        handler.visibleAnnotations.remove(a);
                    }
                    if (handler.invisibleAnnotations != null) {
                        handler.invisibleAnnotations.remove(a);
                    }
                    count("mixin injection dropped (feature lost)");
                    return true;
                }
                Selector out = renamed(owner, sel);
                LegacyRules.MixinShape shape = out.desc == null ? null : rules.mixinShape(owner, out.name, out.desc);
                if (shape != null && (!a.desc.equals(INJECT) || capturedArgs(handler) == 0)) {
                    // the target method's parameters changed; the handler does not see them
                    out = new Selector(out.owner, out.name, shape.newDesc());
                    count("mixin selector given the new method shape");
                }
                if (out.desc == null && a.desc.equals(INJECT) && capturedArgs(handler) > 0) {
                    // a selector by name only into a method whose parameters changed: the override rule gives the old signature
                    OverrideRule byName = overrideRuleByName(owner, out.name);
                    if (byName != null) {
                        out = new Selector(out.owner, out.name, byName.oldDesc());
                    } else {
                        // the target gained an overload since the addon was built (ToolDamageUtil.damage with a cause):
                        // Mixin would take the first one by name, the handler was written for the one its arguments match
                        String only = overloadForHandler(rules.mapType(owner), out.name, handler);
                        if (only != null) {
                            out = new Selector(out.owner, out.name, only);
                            count("mixin injector given its overload");
                        }
                    }
                }
                String retargetedFrom = null;
                OverrideRule ov = null;
                if (out.desc != null && !declares.test(rules.mapType(owner), out.name + rules.mapDesc(out.desc))) {
                    ov = overrideRule(owner, out.name, out.desc);
                    if (ov != null && a.desc.equals(INJECT) && sameReturn(out.desc, ov.newDesc())) {
                        MethodNode bridge = adaptHandler(c, handler, a, out.desc, ov);
                        if (bridge != null) {
                            retargetedFrom = out.desc;
                            out = new Selector(out.owner, ov.newName(), ov.newDesc());
                            if (bridge != handler) {
                                bridges.add(bridge);
                            }
                            count("mixin injector retargeted to new hook");
                        }
                    } else if (a.desc.equals(INJECT) && capturedArgs(handler) == 0) {
                        String only = uniqueByName(rules.mapType(owner), out.name, Type.getReturnType(rules.mapDesc(out.desc)).getDescriptor());
                        if (only != null) {
                            retargetedFrom = out.desc;
                            out = new Selector(out.owner, out.name, only);
                            count("mixin injector retargeted by name");
                        }
                    }
                }
                if (!out.equals(sel) || retargetedFrom != null) {
                    String text = out.toString();
                    if (rm != null && rm.containsKey(raw)) {
                        rm.put(raw, text);
                    } else {
                        methods.set(i, text);
                    }
                    changed = true;
                }
            }
        }
        // @At targets of INVOKE and FIELD points follow member renames
        for (Object o : atList(a)) {
            if (o instanceof AnnotationNode at) {
                changed |= movedAt(c, at, origins);
                changed |= atTarget(c, at);
                if (simpleName(a.desc).equals("Redirect")) {
                    boolean call = redirectCall(c, handler, a, at, target, bridges);
                    changed |= call || redirectShape(c, handler, a, at, bridges);
                } else if (simpleName(a.desc).equals("WrapOperation")) {
                    changed |= redirectCall(c, handler, a, at, target, bridges);
                }
            }
        }
        return changed;
    }

    /**
     * A redirected call to a method whose parameters changed ({@code mixinshape} rule): the call is matched with its new
     * descriptor and a bridge with the new parameters becomes the handler, building the old arguments for the addon's
     * handler. Captured arguments of the enclosing method after the call's arguments pass through.
     */
    private boolean redirectShape(ClassNode c, MethodNode handler, AnnotationNode a, AnnotationNode at, List<MethodNode> bridges) {
        Object point = value(at, "value");
        Object tg = value(at, "target");
        if (!(point instanceof String p) || !p.startsWith("INVOKE") || !(tg instanceof String raw)) {
            return false;
        }
        Map<String, String> rm = refmap.get(c.name);
        String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
        Selector sel = Selector.parse(resolved);
        if (sel == null || sel.owner == null || sel.desc == null) {
            return false;
        }
        LegacyRules.MixinShape shape = rules.mixinShape(sel.owner, sel.name, sel.desc);
        if (shape == null) {
            return false;
        }
        Type[] oldArgs = Type.getArgumentTypes(shape.oldDesc());
        Type[] newArgs = Type.getArgumentTypes(shape.newDesc());
        Type[] hArgs = Type.getArgumentTypes(handler.desc);
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        // static targets: the handler takes the call's arguments; instance targets also take the receiver first
        int receiver = hArgs.length > oldArgs.length && hArgs.length > 0 && !hArgs[0].equals(oldArgs.length > 0 ? oldArgs[0] : null)
                && hArgs[0].getSort() == Type.OBJECT && hArgs[0].getInternalName().equals(sel.owner) ? 1 : 0;
        if (hArgs.length < receiver + oldArgs.length) {
            return false;
        }
        Type[] bArgs = new Type[hArgs.length - oldArgs.length + newArgs.length];
        int k = 0;
        for (int i = 0; i < receiver; i++) {
            bArgs[k++] = hArgs[i];
        }
        for (Type t : newArgs) {
            bArgs[k++] = t;
        }
        for (int i = receiver + oldArgs.length; i < hArgs.length; i++) {
            bArgs[k++] = hArgs[i];
        }
        String bDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), bArgs);
        MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), handler.name + "$neotinkersShape", bDesc, null, null);
        int[] slots = new int[bArgs.length];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < bArgs.length; i++) {
            slots[i] = slot;
            slot += bArgs[i].getSize();
        }
        InsnList code = b.instructions;
        if (!isStatic) {
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int i = 0; i < receiver; i++) {
            code.add(new VarInsnNode(bArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
        }
        for (int i = 0; i < oldArgs.length; i++) {
            ArgSource s = shape.args().get(i);
            if (s.newIndex() >= 0) {
                int bi = receiver + s.newIndex();
                code.add(new VarInsnNode(bArgs[bi].getOpcode(Opcodes.ILOAD), slots[bi]));
                if (s.convOwner() != null) {
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(),
                            "(" + newArgs[s.newIndex()].getDescriptor() + ")" + oldArgs[i].getDescriptor(), false));
                }
            } else if (s.convOwner() != null) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(), "()" + oldArgs[i].getDescriptor(), false));
            } else {
                code.add(LegacyRewriter.defaultValue(oldArgs[i]));
            }
        }
        for (int i = receiver + newArgs.length; i < bArgs.length; i++) {
            code.add(new VarInsnNode(bArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
        }
        int op = isStatic ? Opcodes.INVOKESTATIC : (handler.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL;
        code.add(new MethodInsnNode(op, c.name, handler.name, handler.desc, false));
        code.add(new InsnNode(Type.getReturnType(handler.desc).getOpcode(Opcodes.IRETURN)));
        // the annotation moves to the bridge
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a)) {
            b.visibleAnnotations = new ArrayList<>(List.of(a));
        } else if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(a)) {
            b.invisibleAnnotations = new ArrayList<>(List.of(a));
        }
        String text = new Selector(sel.owner, sel.name, shape.newDesc()).toString();
        if (rm != null && rm.containsKey(raw)) {
            rm.put(raw, text);
        } else {
            set(at, "target", text);
        }
        bridges.add(b);
        count("mixin redirect given the new call shape");
        return true;
    }

    /**
     * A mixin into a class whose method moved ({@code mixinmove} rule): when every injector selects a moved method of the
     * same new class and no handler captures the old method's own arguments, the mixin targets the new class and method.
     * Returns the new target class, or null when nothing moved.
     */
    private String moveTarget(ClassNode c, String target) {
        Map<String, String> rm = refmap.get(c.name);
        List<Object[]> selectors = new ArrayList<>();
        String newOwner = null;
        for (MethodNode m : c.methods) {
            for (AnnotationNode a : all(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (a.desc.equals(SHADOW)) {
                    return null;
                }
                if (!a.desc.startsWith("Lorg/spongepowered/") || !INJECTORS.contains(simpleName(a.desc))) {
                    continue;
                }
                // an @Inject handler may take the target's arguments when the new method has exactly those parameters
                int captured = a.desc.equals(INJECT) ? capturedArgs(m) : 0;
                if (a.desc.equals(INJECT) ? captured < 0 : !simpleName(a.desc).equals("Redirect")) {
                    return null;
                }
                List<Object> methods = listValue(a, "method");
                if (methods == null) {
                    return null;
                }
                for (int i = 0; i < methods.size(); i++) {
                    if (!(methods.get(i) instanceof String raw)) {
                        return null;
                    }
                    String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
                    Selector sel = Selector.parse(resolved);
                    LegacyRules.MixinMove move = sel == null ? null : rules.mixinMove(sel.owner != null ? sel.owner : target, sel.name);
                    if (move == null || (newOwner != null && !newOwner.equals(move.newOwner())) || (captured > 0 && !sameArgs(m, captured, move.newDesc()))) {
                        return null;
                    }
                    newOwner = move.newOwner();
                    selectors.add(new Object[] {methods, i, raw, move});
                }
            }
        }
        for (FieldNode f : c.fields) {
            if (has(f.visibleAnnotations, SHADOW) || has(f.invisibleAnnotations, SHADOW)) {
                return null;
            }
        }
        if (newOwner == null) {
            return null;
        }
        for (Object[] e : selectors) {
            @SuppressWarnings("unchecked") List<Object> methods = (List<Object>) e[0];
            LegacyRules.MixinMove move = (LegacyRules.MixinMove) e[3];
            String text = move.newName() + move.newDesc();
            if (rm != null && rm.containsKey((String) e[2])) {
                rm.put((String) e[2], text);
            } else {
                methods.set((Integer) e[1], text);
            }
        }
        for (AnnotationNode a : all(c.visibleAnnotations, c.invisibleAnnotations)) {
            if (a.desc.equals(MIXIN) && a.values != null) {
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if ("targets".equals(a.values.get(i))) {
                        a.values.remove(i);
                        a.values.remove(i);
                        i -= 2;
                    }
                }
                set(a, "value", new ArrayList<>(List.of(Type.getObjectType(newOwner))));
            }
        }
        count("mixin moved to the class that has the code now");
        return newOwner;
    }

    /** The method an injector selects (its first selector), by name. */
    private String injectedName(ClassNode c, AnnotationNode a) {
        Object v = value(a, "method");
        String raw = v instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof String s ? s : v instanceof String s ? s : null;
        if (raw == null) {
            return null;
        }
        Map<String, String> rm = refmap.get(c.name);
        Selector sel = Selector.parse(rm != null && rm.containsKey(raw) ? rm.get(raw) : raw);
        return sel == null ? null : sel.name;
    }

    /**
     * A redirected call that changed shape ({@code mixincall} rule): the new call is redirected to a bridge that builds the
     * old call's arguments for the addon's handler and keeps the new call's arguments at hand while it runs; the old call
     * inside the handler (the redirected call, made after all) becomes the new call.
     */
    private boolean redirectCall(ClassNode c, MethodNode handler, AnnotationNode a, AnnotationNode at, String target, List<MethodNode> bridges) {
        Object point = value(at, "value");
        Object tg = value(at, "target");
        if (!(point instanceof String p) || !p.startsWith("INVOKE") || !(tg instanceof String raw)) {
            return false;
        }
        Map<String, String> rm = refmap.get(c.name);
        String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
        Selector sel = Selector.parse(resolved);
        String in = injectedName(c, a);
        if (sel == null || sel.owner == null || sel.desc == null || in == null) {
            return false;
        }
        LegacyRules.MixinCall call = rules.mixinCall(target, in, sel.owner, sel.name, sel.desc);
        if (call == null) {
            return false;
        }
        Type[] oldArgs = Type.getArgumentTypes(call.oldDesc());
        boolean oldInstance = call.args().size() == oldArgs.length + 1;
        Type[] oldFull = new Type[call.args().size()];
        for (int i = 0; i < oldFull.length; i++) {
            oldFull[i] = oldInstance && i == 0 ? Type.getObjectType(call.owner()) : oldArgs[i - (oldInstance ? 1 : 0)];
        }
        Type[] newArgs = Type.getArgumentTypes(call.newDesc());
        boolean newInstance = !call.kind().equals("static");
        Type[] newFull = new Type[newArgs.length + (newInstance ? 1 : 0)];
        for (int j = 0; j < newFull.length; j++) {
            newFull[j] = newInstance && j == 0 ? Type.getObjectType(call.newOwner()) : newArgs[j - (newInstance ? 1 : 0)];
        }
        Type ret = Type.getReturnType(call.oldDesc());
        Type[] hArgs = Type.getArgumentTypes(handler.desc);
        if (!ret.equals(Type.getReturnType(call.newDesc())) || !ret.equals(Type.getReturnType(handler.desc)) || hArgs.length < oldFull.length) {
            return false;
        }
        // where each new argument comes from in the handler's own call: an old argument passed one to one, or the redirected call
        int[] passed = new int[newFull.length];
        Arrays.fill(passed, -1);
        for (int i = 0; i < oldFull.length; i++) {
            ArgSource s = call.args().get(i);
            if (s.newIndex() >= 0 && s.convOwner() == null && passed[s.newIndex()] < 0) {
                passed[s.newIndex()] = i;
            }
        }
        // a WrapOperation handler takes the call's arguments, the original operation, then captured locals
        boolean wrap = simpleName(a.desc).equals("WrapOperation");
        if (wrap && (hArgs.length <= oldFull.length || !hArgs[oldFull.length].getDescriptor().equals(OPERATION))) {
            return false;
        }
        for (int j = 0; j < newFull.length; j++) {
            if (!wrap && passed[j] < 0 && newFull[j].getSort() != Type.OBJECT && newFull[j].getSort() != Type.ARRAY) {
                return false;
            }
        }
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        String rt = "neotinkers/legacy/mc/LegacyRedirects";
        // the handler's own old call becomes the new call
        String origName = handler.name + "$neotinkersOriginal";
        MethodNode orig = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, origName, Type.getMethodDescriptor(ret, oldFull), null, null);
        int[] oSlots = new int[oldFull.length];
        for (int i = 0, slot = 0; i < oldFull.length; i++) {
            oSlots[i] = slot;
            slot += oldFull[i].getSize();
        }
        for (int j = 0; j < newFull.length; j++) {
            if (passed[j] >= 0) {
                orig.instructions.add(new VarInsnNode(oldFull[passed[j]].getOpcode(Opcodes.ILOAD), oSlots[passed[j]]));
            } else {
                orig.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(j));
                orig.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rt, "arg", "(I)Ljava/lang/Object;", false));
                orig.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, newFull[j].getInternalName()));
            }
        }
        int newOp = call.kind().equals("static") ? Opcodes.INVOKESTATIC : call.kind().equals("interface") ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
        orig.instructions.add(new MethodInsnNode(newOp, call.newOwner(), call.newName(), call.newDesc(), newOp == Opcodes.INVOKEINTERFACE));
        orig.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        boolean usesOriginal = false;
        for (AbstractInsnNode n : wrap ? new AbstractInsnNode[0] : handler.instructions.toArray()) {
            if (n instanceof MethodInsnNode mi && mi.name.equals(call.name()) && mi.desc.equals(call.oldDesc())
                    && (mi.getOpcode() == Opcodes.INVOKESTATIC) != oldInstance
                    && (mi.owner.equals(call.owner()) || rules.mapType(mi.owner).equals(rules.mapType(call.owner())))) {
                handler.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, c.name, origName, orig.desc, false));
                usesOriginal = true;
            }
        }
        if (usesOriginal) {
            bridges.add(orig);
        }
        // the bridge that receives the new call
        Type[] bArgs = new Type[newFull.length + hArgs.length - oldFull.length];
        System.arraycopy(newFull, 0, bArgs, 0, newFull.length);
        System.arraycopy(hArgs, oldFull.length, bArgs, newFull.length, hArgs.length - oldFull.length);
        MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), handler.name + "$neotinkersCall",
                Type.getMethodDescriptor(ret, bArgs), null, null);
        int[] slots = new int[bArgs.length];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < bArgs.length; i++) {
            slots[i] = slot;
            slot += bArgs[i].getSize();
        }
        int prev = slot;
        int result = slot + 1;
        InsnList code = b.instructions;
        code.add(new org.objectweb.asm.tree.LdcInsnNode(newFull.length));
        code.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        for (int j = 0; j < newFull.length; j++) {
            if (newFull[j].getSort() == Type.OBJECT || newFull[j].getSort() == Type.ARRAY || wrap) {
                code.add(new InsnNode(Opcodes.DUP));
                code.add(new org.objectweb.asm.tree.LdcInsnNode(j));
                code.add(new VarInsnNode(newFull[j].getOpcode(Opcodes.ILOAD), slots[j]));
                box(code, newFull[j]);
                code.add(new InsnNode(Opcodes.AASTORE));
            }
        }
        if (!wrap) {
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rt, "swap", "([Ljava/lang/Object;)Ljava/lang/Object;", false));
        }
        code.add(new VarInsnNode(Opcodes.ASTORE, prev));
        if (!isStatic) {
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int i = 0; i < oldFull.length; i++) {
            ArgSource s = call.args().get(i);
            if (s.newIndex() >= 0) {
                code.add(new VarInsnNode(bArgs[s.newIndex()].getOpcode(Opcodes.ILOAD), slots[s.newIndex()]));
                if (s.convOwner() != null) {
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(),
                            "(" + newFull[s.newIndex()].getDescriptor() + ")" + hArgs[i].getDescriptor(), false));
                }
            } else if (s.convOwner() != null) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(), "()" + hArgs[i].getDescriptor(), false));
            } else {
                code.add(LegacyRewriter.defaultValue(hArgs[i]));
            }
        }
        for (int i = newFull.length; i < bArgs.length; i++) {
            code.add(new VarInsnNode(bArgs[i].getOpcode(Opcodes.ILOAD), slots[i]));
            if (wrap && i == newFull.length) {
                // the handler's original takes the old arguments: an adapter makes the new call from them
                StringBuilder map = new StringBuilder();
                for (int j = 0; j < newFull.length; j++) {
                    map.append(j == 0 ? "" : ",").append(passed[j]);
                }
                code.add(new VarInsnNode(Opcodes.ALOAD, prev));
                code.add(new org.objectweb.asm.tree.LdcInsnNode(map.toString()));
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rt, "operation", "(Ljava/lang/Object;[Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;", false));
                code.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, OPERATION.substring(1, OPERATION.length() - 1)));
            }
        }
        int op = isStatic ? Opcodes.INVOKESTATIC : (handler.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL;
        code.add(new MethodInsnNode(op, c.name, handler.name, handler.desc, false));
        if (ret.getSort() != Type.VOID) {
            code.add(new VarInsnNode(ret.getOpcode(Opcodes.ISTORE), result));
        }
        if (!wrap) {
            code.add(new VarInsnNode(Opcodes.ALOAD, prev));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rt, "restore", "(Ljava/lang/Object;)V", false));
        }
        if (ret.getSort() != Type.VOID) {
            code.add(new VarInsnNode(ret.getOpcode(Opcodes.ILOAD), result));
        }
        // parameter annotations of the captured arguments (@Local) move with them
        if (handler.visibleParameterAnnotations != null || handler.invisibleParameterAnnotations != null) {
            b.visibleParameterAnnotations = shiftParams(handler.visibleParameterAnnotations, oldFull.length, newFull.length, bArgs.length);
            b.invisibleParameterAnnotations = shiftParams(handler.invisibleParameterAnnotations, oldFull.length, newFull.length, bArgs.length);
            handler.visibleParameterAnnotations = null;
            handler.invisibleParameterAnnotations = null;
        }
        code.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a)) {
            b.visibleAnnotations = new ArrayList<>(List.of(a));
        } else if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(a)) {
            b.invisibleAnnotations = new ArrayList<>(List.of(a));
        }
        String text = new Selector(call.newOwner(), call.newName(), call.newDesc()).toString();
        if (rm != null && rm.containsKey(raw)) {
            rm.put(raw, text);
        } else {
            set(at, "target", text);
        }
        bridges.add(b);
        count("mixin redirect given the new call");
        return true;
    }

    private static final String OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";

    @SuppressWarnings("unchecked")
    private static List<AnnotationNode>[] shiftParams(List<AnnotationNode>[] old, int oldFull, int newFull, int count) {
        if (old == null) {
            return null;
        }
        List<AnnotationNode>[] out = (List<AnnotationNode>[]) new List<?>[count];
        for (int i = oldFull; i < old.length; i++) {
            int to = i - oldFull + newFull;
            if (to < count) {
                out[to] = old[i];
            }
        }
        return out;
    }

    private static void box(InsnList code, Type t) {
        String owner = switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
        if (owner != null) {
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, "valueOf", "(" + t.getDescriptor() + ")L" + owner + ";", false));
        }
    }

    /**
     * An INVOKE injection point whose call is gone from the target method or moved ({@code mixinat} rule): the point
     * becomes the call at the same place in 1.21.1's code.
     */
    private boolean movedAt(ClassNode c, AnnotationNode at, List<Selector> origins) {
        Object point = value(at, "value");
        Object tg = value(at, "target");
        if (!(point instanceof String p) || !p.equals("INVOKE") || !(tg instanceof String raw)) {
            return false;
        }
        Map<String, String> rm = refmap.get(c.name);
        String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
        int ordinal = value(at, "ordinal") instanceof Integer i ? i : -1;
        for (Selector o : origins) {
            LegacyRules.MixinAt moved = rules.mixinAt(o.owner, o.name, o.desc, resolved, ordinal);
            if (moved == null) {
                continue;
            }
            if (rm != null && rm.containsKey(raw)) {
                rm.put(raw, moved.newTarget());
            } else {
                set(at, "target", moved.newTarget());
            }
            set(at, "ordinal", moved.newOrdinal());
            count("mixin injection point moved");
            return true;
        }
        return false;
    }

    /**
     * A mixin that adds constants to an enum builds them as itself ({@code new ThisMixin(name, ordinal, ...)}, which Mixin
     * turns into the target's constructor). A superctor rule for the target's constructor converts those arguments, and
     * the mixin's placeholder constructor takes the new shape.
     */
    private boolean enumConstants(ClassNode c, String target) {
        Map<String, String> retyped = new HashMap<>();
        for (MethodNode m : c.methods) {
            if (m.instructions == null || m.name.equals("<init>")) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.owner.equals(c.name)
                        && mi.name.equals("<init>") && mi.desc.startsWith("(Ljava/lang/String;I")) {
                    LegacyRules.SuperCtorRule sr = rules.superCtorRule(target, mi.desc);
                    if (sr == null) {
                        continue;
                    }
                    m.instructions.insertBefore(mi, LegacyRewriter.superCtorOps(sr));
                    retyped.put(mi.desc, sr.newDesc());
                    mi.desc = sr.newDesc();
                    count("enum constant constructor adapted");
                }
            }
        }
        for (MethodNode m : c.methods) {
            String d = m.name.equals("<init>") ? retyped.get(m.desc) : null;
            if (d != null) {
                m.desc = d;
                m.signature = null;
                m.localVariables = null;
                m.parameters = null;
                m.visibleParameterAnnotations = null;
                m.invisibleParameterAnnotations = null;
                m.visibleAnnotableParameterCount = 0;
                m.invisibleAnnotableParameterCount = 0;
            }
        }
        return !retyped.isEmpty();
    }

    private boolean atTarget(ClassNode c, AnnotationNode at) {
        Object point = value(at, "value");
        Object tg = value(at, "target");
        if (!(point instanceof String p) || !(tg instanceof String raw) || !(p.startsWith("INVOKE") || p.equals("FIELD"))) {
            return false;
        }
        Map<String, String> rm = refmap.get(c.name);
        String resolved = rm != null && rm.containsKey(raw) ? rm.get(raw) : raw;
        Selector sel = Selector.parse(resolved);
        if (sel == null || sel.owner == null) {
            return false;
        }
        Selector out;
        if (p.equals("FIELD") || (sel.desc != null && !sel.desc.startsWith("("))) {
            MemberRule r = sel.desc == null ? null : fieldRule(sel.owner, sel.name, sel.desc);
            if (r == null || r.action() != Action.RENAME) {
                return false;
            }
            out = new Selector(rules.mapType(r.newOwner()).equals(rules.mapType(sel.owner)) ? sel.owner : r.newOwner(), r.newName(),
                    r.newDesc() != null ? r.newDesc() : sel.desc, true);
        } else {
            out = renamed(sel.owner, sel);
        }
        if (out.equals(sel)) {
            return false;
        }
        if (rm != null && rm.containsKey(raw)) {
            rm.put(raw, out.toString());
        } else {
            set(at, "target", out.toString());
        }
        count("mixin target renamed");
        return true;
    }

    /** Applies a method rename rule to a selector (STATIC redirects cannot be followed into the target's code). */
    private Selector renamed(String owner, Selector sel) {
        if (sel.desc == null) {
            // a selector by name only: renamed when the 1.21.1 class lacks the name and one rename rule covers it
            String finalOwner = rules.mapType(owner);
            List<String> methods = methodsOf.apply(finalOwner);
            if (methods == null || methods.stream().anyMatch(m -> m.startsWith(sel.name + "("))) {
                return sel;
            }
            MemberRule only = null;
            for (MemberRule r : rules.methodRules(sel.name)) {
                if (r.action() == Action.RENAME && ownerMatches(r.owner(), owner)) {
                    if (only != null && !only.newName().equals(r.newName())) {
                        return sel;
                    }
                    only = r;
                }
            }
            return only == null ? sel : new Selector(sel.owner, only.newName(), null);
        }
        MemberRule r = methodRule(owner, sel.name, sel.desc);
        if (r == null || r.action() != Action.RENAME) {
            return sel;
        }
        return new Selector(sel.owner, r.newName(), r.newDesc() != null ? r.newDesc() : sel.desc);
    }

    /**
     * Gives an {@code @Inject} handler the shape the new hook needs. Returns the handler itself when it captures no
     * arguments (only the callback info), a new bridge carrying the annotation when it captured all the old arguments,
     * or null when the handler cannot be adapted (local captures).
     */
    private MethodNode adaptHandler(ClassNode c, MethodNode handler, AnnotationNode a, String oldDesc, OverrideRule ov) {
        int captured = capturedArgs(handler);
        Type[] hArgs = Type.getArgumentTypes(handler.desc);
        if (captured < 0 || captured + 1 != hArgs.length) {
            return null;
        }
        if (captured == 0) {
            return handler;
        }
        Type[] oldArgs = Type.getArgumentTypes(oldDesc);
        if (captured != oldArgs.length || ov.args().size() != oldArgs.length) {
            return null;
        }
        Type[] newArgs = Type.getArgumentTypes(ov.newDesc());
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        Type[] bArgs = Arrays.copyOf(newArgs, newArgs.length + 1);
        bArgs[newArgs.length] = hArgs[captured];
        String bDesc = Type.getMethodDescriptor(Type.VOID_TYPE, bArgs);
        MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), handler.name + "$neotinkersBridge", bDesc, null, null);
        int[] slots = new int[bArgs.length];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < bArgs.length; i++) {
            slots[i] = slot;
            slot += bArgs[i].getSize();
        }
        InsnList code = b.instructions;
        if (!isStatic) {
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int i = 0; i < oldArgs.length; i++) {
            ArgSource s = ov.args().get(i);
            if (s.isThis()) {
                if (isStatic) {
                    code.add(LegacyRewriter.defaultValue(oldArgs[i]));
                } else {
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(), "(Ljava/lang/Object;)" + oldArgs[i].getDescriptor(), false));
                }
            } else if (s.newIndex() >= 0) {
                code.add(new VarInsnNode(newArgs[s.newIndex()].getOpcode(Opcodes.ILOAD), slots[s.newIndex()]));
                if (s.convOwner() != null) {
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(),
                            "(" + newArgs[s.newIndex()].getDescriptor() + ")" + oldArgs[i].getDescriptor(), false));
                }
            } else if (s.convOwner() != null) {
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, s.convOwner(), s.convName(), "()" + oldArgs[i].getDescriptor(), false));
            } else {
                code.add(LegacyRewriter.defaultValue(oldArgs[i]));
            }
        }
        code.add(new VarInsnNode(Opcodes.ALOAD, slots[newArgs.length]));
        int op = isStatic ? Opcodes.INVOKESTATIC : (handler.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL;
        code.add(new MethodInsnNode(op, c.name, handler.name, handler.desc, false));
        code.add(new InsnNode(Opcodes.RETURN));
        // the annotation moves to the bridge; the old handler stays as a plain method the bridge calls
        b.visibleAnnotations = new ArrayList<>(List.of(a));
        if (handler.visibleAnnotations != null) {
            handler.visibleAnnotations.remove(a);
        }
        if (handler.invisibleAnnotations != null) {
            handler.invisibleAnnotations.remove(a);
        }
        return b;
    }

    /** Number of target arguments an {@code @Inject} handler captures before its callback info; -1 when it has none. */
    private static int capturedArgs(MethodNode handler) {
        Type[] args = Type.getArgumentTypes(handler.desc);
        for (int i = 0; i < args.length; i++) {
            String d = args[i].getDescriptor();
            if (d.equals(CI) || d.equals(CIR)) {
                return i;
            }
        }
        return -1;
    }

    /** True when the handler's first {@code captured} parameters are exactly the parameters of the method {@code desc} */
    private boolean sameArgs(MethodNode handler, int captured, String desc) {
        Type[] h = Type.getArgumentTypes(rules.mapDesc(handler.desc));
        Type[] n = Type.getArgumentTypes(rules.mapDesc(desc));
        if (n.length != captured) {
            return false;
        }
        for (int i = 0; i < captured; i++) {
            if (!h[i].equals(n[i])) {
                return false;
            }
        }
        return true;
    }

    private boolean sameReturn(String oldDesc, String newDesc) {
        return Type.getReturnType(rules.mapDesc(oldDesc)).equals(Type.getReturnType(rules.mapDesc(newDesc)));
    }

    /**
     * When a class outside the addon has several methods of that name, the descriptor (final names) of the one whose
     * parameters are the handler's captured arguments; null when there are not several or not exactly one fits.
     */
    private String overloadForHandler(String finalOwner, String name, MethodNode handler) {
        int captured = capturedArgs(handler);
        if (captured <= 0) {
            return null;
        }
        Type[] handlerArgs = Type.getArgumentTypes(rules.mapDesc(handler.desc));
        List<String> candidates = new ArrayList<>();
        for (String nd : methodsOf.apply(finalOwner)) {
            int p = nd.indexOf('(');
            if (nd.substring(0, p).equals(name)) {
                candidates.add(nd.substring(p));
            }
        }
        if (candidates.size() < 2) {
            return null;
        }
        String found = null;
        for (String desc : candidates) {
            Type[] args = Type.getArgumentTypes(desc);
            if (args.length != captured) {
                continue;
            }
            boolean same = true;
            for (int i = 0; i < captured && same; i++) {
                same = args[i].equals(handlerArgs[i]);
            }
            if (same) {
                if (found != null) {
                    return null;
                }
                found = desc;
            }
        }
        return found;
    }

    /** The descriptor of the only method with this name and return type in the class, or null. */
    private String uniqueByName(String finalOwner, String name, String finalReturn) {
        String found = null;
        for (String nd : methodsOf.apply(finalOwner)) {
            int p = nd.indexOf('(');
            if (nd.substring(0, p).equals(name) && Type.getReturnType(nd.substring(p)).getDescriptor().equals(finalReturn)) {
                if (found != null) {
                    return null;
                }
                found = nd.substring(p);
            }
        }
        return found;
    }

    /* Shadows */

    private boolean shadowMethod(ClassNode c, MethodNode m, String target) {
        MemberRule r = methodRule(target, m.name, m.desc);
        if (r == null || r.action() != Action.RENAME) {
            return false;
        }
        String oldName = m.name, oldDesc = m.desc;
        m.name = r.newName();
        if (r.newDesc() != null) {
            m.desc = r.newDesc();
        }
        for (MethodNode x : c.methods) {
            for (AbstractInsnNode in = x.instructions == null ? null : x.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode mi && mi.owner.equals(c.name) && mi.name.equals(oldName) && mi.desc.equals(oldDesc)) {
                    mi.name = m.name;
                    mi.desc = m.desc;
                }
            }
        }
        count("mixin shadow renamed");
        return true;
    }

    /**
     * Shadows that cannot apply any more but are not needed: an abstract shadow of a method the target now only inherits
     * (1.20.1 {@code Horse.getArmor} is {@code Mob.getBodyArmorItem}) goes, so the mixin's calls reach the inherited method;
     * shadow fields the mixin never reads or writes go (their target may be gone, as {@code Horse.ARMOR_MODIFIER_UUID}).
     */
    private boolean dropStaleShadows(ClassNode c, String target) {
        boolean changed = false;
        String finalTarget = rules.mapType(target);
        for (MethodNode m : new ArrayList<>(c.methods)) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0
                    || !(has(m.visibleAnnotations, SHADOW) || has(m.invisibleAnnotations, SHADOW))) {
                continue;
            }
            String nd = m.name + rules.mapDesc(m.desc);
            if (declares.test(finalTarget, nd)) {
                continue;
            }
            if (!inherits(finalTarget, nd)) {
                // the target no longer has the method at all: a shadow nothing calls goes, one that is called stays
                // (Mixin then reports it, as it would have)
                if (hierarchy.node(finalTarget) != null && !methodUsed(c, m)) {
                    c.methods.remove(m);
                    count("unused mixin shadow of a removed method dropped");
                    changed = true;
                }
                continue;
            }
            c.methods.remove(m);
            count("mixin shadow of an inherited method dropped");
            changed = true;
        }
        for (FieldNode f : new ArrayList<>(c.fields)) {
            if (!(has(f.visibleAnnotations, SHADOW) || has(f.invisibleAnnotations, SHADOW)) || fieldUsed(c, f)) {
                continue;
            }
            c.fields.remove(f);
            count("unused mixin shadow field dropped");
            changed = true;
        }
        return changed;
    }

    /** True when a method of the mixin calls the (shadow) method */
    private static boolean methodUsed(ClassNode c, MethodNode shadow) {
        for (MethodNode x : c.methods) {
            for (AbstractInsnNode in = x.instructions == null ? null : x.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(c.name) && mi.name.equals(shadow.name)
                        && mi.desc.equals(shadow.desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Mixin targets written as text (the {@code targets} of a mixin into a private class) under their 1.21.1 names, as
     * class targets are renamed with every other type.
     */
    private boolean mapTargetNames(ClassNode c) {
        boolean changed = false;
        for (AnnotationNode a : all(c.visibleAnnotations, c.invisibleAnnotations)) {
            if (!a.desc.equals(MIXIN) || a.values == null) {
                continue;
            }
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("targets".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?> l) {
                    List<Object> mapped = new ArrayList<>();
                    for (Object o : l) {
                        if (o instanceof String s) {
                            String m = rules.mapType(s.replace('.', '/')).replace('/', '.');
                            changed |= !m.equals(s);
                            mapped.add(m);
                        } else {
                            mapped.add(o);
                        }
                    }
                    a.values.set(i + 1, mapped);
                }
            }
        }
        if (changed) {
            count("mixin target name mapped");
        }
        return changed;
    }

    /**
     * Interfaces a mixin lists only because its target implements them (so the mixin compiles) and that no longer exist:
     * Mixin would fail on them, and the target keeps the ones it has. Interfaces of Java itself are never touched.
     */
    private boolean dropMissingInterfaces(ClassNode c) {
        boolean changed = false;
        for (String i : new ArrayList<>(c.interfaces)) {
            String fin = rules.mapType(i);
            if (!fin.startsWith("java/") && !fin.startsWith("javax/") && hierarchy.node(fin) == null) {
                c.interfaces.remove(i);
                count("mixin interface that no longer exists dropped");
                changed = true;
            }
        }
        return changed;
    }

    private boolean inherits(String finalClass, String nameAndDesc) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        Hierarchy.Node n = hierarchy.node(finalClass);
        String sup = n == null ? null : n.superName();
        while (sup != null && seen.add(sup)) {
            if (declares.test(sup, nameAndDesc)) {
                return true;
            }
            Hierarchy.Node s = hierarchy.node(sup);
            sup = s == null ? null : s.superName();
        }
        return false;
    }

    private static boolean fieldUsed(ClassNode c, FieldNode f) {
        for (MethodNode x : c.methods) {
            for (AbstractInsnNode in = x.instructions == null ? null : x.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof FieldInsnNode fi && fi.owner.equals(c.name) && fi.name.equals(f.name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean shadowField(ClassNode c, FieldNode f, String target) {
        MemberRule r = fieldRule(target, f.name, f.desc);
        if (r == null || r.action() != Action.RENAME) {
            return false;
        }
        String oldName = f.name, oldDesc = f.desc;
        f.name = r.newName();
        if (r.newDesc() != null) {
            f.desc = r.newDesc();
        }
        for (MethodNode x : c.methods) {
            for (AbstractInsnNode in = x.instructions == null ? null : x.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof FieldInsnNode fi && fi.owner.equals(c.name) && fi.name.equals(oldName) && fi.desc.equals(oldDesc)) {
                    fi.name = f.name;
                    fi.desc = f.desc;
                }
            }
        }
        count("mixin shadow renamed");
        return true;
    }

    /* Rules */

    private boolean ownerMatches(String ruleOwner, String owner) {
        String finalRule = rules.mapType(ruleOwner);
        String finalOwner = rules.mapType(owner);
        return finalRule.equals(finalOwner) || ruleOwner.equals(owner) || hierarchy.isSubtype(finalOwner, finalRule);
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

    /** The one override rule for a method of that name on the owner, or null (none or several). */
    private OverrideRule overrideRuleByName(String owner, String name) {
        OverrideRule found = null;
        for (OverrideRule r : rules.overrideRulesNamed(name)) {
            if (ownerMatches(r.owner(), owner)) {
                if (found != null) {
                    return null;
                }
                found = r;
            }
        }
        return found;
    }

    private OverrideRule overrideRule(String owner, String name, String oldDesc) {
        for (OverrideRule r : rules.overrideRules(name + oldDesc)) {
            if (ownerMatches(r.owner(), owner)) {
                return r;
            }
        }
        return null;
    }

    /* Text types in annotations */

    private boolean mapAnnotationTypes(AnnotationNode a) {
        if (a.values == null) {
            return false;
        }
        boolean changed = false;
        for (int i = 1; i < a.values.size(); i += 2) {
            Object v = a.values.get(i);
            Object mapped = mapValue(v);
            if (mapped != v) {
                a.values.set(i, mapped);
                changed = true;
            }
        }
        return changed;
    }

    private Object mapValue(Object v) {
        if (v instanceof String s) {
            String m = mapTypesInText(s);
            return m.equals(s) ? v : m;
        }
        if (v instanceof AnnotationNode n) {
            mapAnnotationTypes(n);
            return v;
        }
        if (v instanceof List<?> l) {
            List<Object> copy = new ArrayList<>(l);
            boolean changed = false;
            for (int i = 0; i < copy.size(); i++) {
                Object m = mapValue(copy.get(i));
                if (m != copy.get(i)) {
                    copy.set(i, m);
                    changed = true;
                }
            }
            return changed ? copy : v;
        }
        return v;
    }

    String mapTypesInText(String text) {
        Matcher m = TYPE_IN_STRING.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement("L" + rules.mapType(m.group(1)) + ";"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /* Helpers */

    private void count(String what) {
        counts.merge(what, 1, Integer::sum);
    }

    private static boolean has(List<AnnotationNode> list, String desc) {
        if (list != null) {
            for (AnnotationNode a : list) {
                if (a.desc.equals(desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<AnnotationNode> all(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) {
            out.addAll(a);
        }
        if (b != null) {
            out.addAll(b);
        }
        return out;
    }

    private static String simpleName(String desc) {
        String n = desc.substring(1, desc.length() - 1);
        return n.substring(n.lastIndexOf('/') + 1);
    }

    static Object value(AnnotationNode a, String key) {
        if (a.values != null) {
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if (key.equals(a.values.get(i))) {
                    return a.values.get(i + 1);
                }
            }
        }
        return null;
    }

    private static void set(AnnotationNode a, String key, Object v) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (key.equals(a.values.get(i))) {
                a.values.set(i + 1, v);
                return;
            }
        }
        a.values.add(key);
        a.values.add(v);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listValue(AnnotationNode a, String key) {
        Object v = value(a, key);
        if (v instanceof List<?> l) {
            List<Object> mutable = new ArrayList<>(l);
            set(a, key, mutable);
            return mutable;
        }
        if (v instanceof String s) {
            List<Object> mutable = new ArrayList<>(List.of(s));
            set(a, key, mutable);
            return mutable;
        }
        return null;
    }

    private static List<?> atList(AnnotationNode a) {
        Object v = value(a, "at");
        if (v instanceof List<?> l) {
            return l;
        }
        return v == null ? List.of() : List.of(v);
    }

    /** A Mixin member selector: {@code Lowner;name(desc)}, {@code name(desc)}, {@code Lowner;name:desc} or a bare name. */
    record Selector(String owner, String name, String desc, boolean field) {
        Selector(String owner, String name, String desc) {
            this(owner, name, desc, desc != null && !desc.startsWith("("));
        }

        static Selector parse(String s) {
            String t = s.trim();
            if (t.isEmpty() || t.contains("{") || t.contains(" ")) {
                return null;
            }
            String owner = null;
            if (t.startsWith("L") && t.indexOf(';') > 0) {
                owner = t.substring(1, t.indexOf(';'));
                t = t.substring(t.indexOf(';') + 1);
            }
            int p = t.indexOf('(');
            if (p >= 0) {
                return new Selector(owner, t.substring(0, p), t.substring(p), false);
            }
            int colon = t.indexOf(':');
            if (colon >= 0) {
                return new Selector(owner, t.substring(0, colon), t.substring(colon + 1), true);
            }
            return new Selector(owner, t, null, false);
        }

        @Override
        public String toString() {
            String o = owner == null ? "" : "L" + owner + ";";
            if (desc == null) {
                return o + name;
            }
            return o + name + (field ? ":" : "") + desc;
        }
    }
}
