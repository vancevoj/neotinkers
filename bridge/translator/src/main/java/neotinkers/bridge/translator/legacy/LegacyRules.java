package neotinkers.bridge.translator.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The legacy rewrite rules: how Forge 1.20.1 / Minecraft 1.20.1 references become NeoForge 21.1 / Minecraft 1.21.1
 * ones. Parsed from {@code legacy-rules.txt}; see {@code bridge/docs/code-addons.md} for the format.
 * <p>
 * Names in rules are Mojang 1.20.1 names with the addon's own (Forge) types: rules are applied after the SRG remap
 * and before the type renames. Helper and factory descriptors are derived from the rule, so the runtime helper must
 * declare exactly that shape (in final, renamed types).
 */
public final class LegacyRules {
    /** What a member rule does with a matching reference. */
    public enum Action {
        /** Same kind of access, new name (and optionally new owner or descriptor). */
        RENAME,
        /** Replaced by a static helper call; an instance receiver becomes the first argument. */
        STATIC,
        /** Constructor call replaced by a static factory; the NEW/DUP pair is removed. */
        FACTORY
    }

    /** A method or field rule. {@code desc} may be {@code *} for renames that apply to every descriptor. */
    public record MemberRule(boolean field, String owner, String name, String desc, Action action, String newOwner,
                             String newName, String newDesc, String superName, int line) {
        /** True when super calls to the member may use a static helper ({@link #superName()}). */
        public boolean superSafe() {
            return superName != null;
        }

        public boolean anyDesc() {
            return "*".equals(desc);
        }

        @Override
        public String toString() {
            return (field ? "field " : "method ") + owner + "." + name + desc + " -> " + action + " " + newOwner + "." + newName
                    + (newDesc == null ? "" : newDesc) + " (line " + line + ")";
        }
    }

    /**
     * An old argument for an override bridge, built from the new method's arguments.
     *
     * @param newIndex  index of the new argument it comes from, or -1 for a constant/supplier
     * @param convOwner static converter owner (null: identity)
     * @param convName  static converter name
     * @param constant  "null" for a null constant, else null
     */
    public record ArgSource(int newIndex, String convOwner, String convName, String constant) {
        /** {@code this:owner.method}: the receiver, through {@code owner.method(Object)} */
        public static final int THIS = -2;

        public boolean isThis() {
            return newIndex == THIS;
        }
    }

    /**
     * An addon method overriding {@code owner.name oldDesc} also gets a bridge with {@code newName newDesc} that
     * converts its arguments and calls the old method. Super calls to the old member are bridged the same way.
     *
     * @param args    one source per old argument
     * @param retOwner converter for the return value (old to new), null for identity
     */
    /**
     * An addon method overriding {@code owner.name oldDesc} also gets a bridge with {@code newName newDesc} that
     * converts its arguments and calls the old method. Super calls to the old member are bridged the same way.
     *
     * @param args          one source per old argument, built from the new arguments
     * @param retOwner      converter for the return value (old to new; {@code ()new} when the old method is void), null for identity
     * @param pre           static void calls made with new arguments before the old method runs (to stash context)
     * @param superArgs     one source per new argument, built from the old arguments, for super calls; null to invert {@code args}
     * @param superRetOwner converter for a super call's return value (new to old), null for identity
     */
    public record OverrideRule(String owner, String name, String oldDesc, String newName, String newDesc, List<ArgSource> args,
                               String retOwner, String retName, List<ArgSource> pre, List<ArgSource> superArgs,
                               String superRetOwner, String superRetName, int line) {
    }

    /**
     * A super or this constructor call (no NEW to replace) whose signature changed: the arguments on the stack are
     * adapted with a few stack operations, then the new constructor is called.
     *
     * @param ops "swap", "dup2", "pop" or {@code conv:owner.method:desc} (a static call on the top values), applied in order
     */
    public record SuperCtorRule(String owner, String oldDesc, String newDesc, List<String> ops, int line) {
    }

    private final Map<String, String> exactTypes = new LinkedHashMap<>();
    private final List<String[]> prefixTypes = new ArrayList<>();
    /** name -> rules with that member name (any owner). */
    private final Map<String, List<MemberRule>> methods = new HashMap<>();
    private final Map<String, List<MemberRule>> fields = new HashMap<>();
    private final Map<String, List<MemberRule>> constructors = new HashMap<>();
    private final Map<String, List<OverrideRule>> overrides = new HashMap<>();
    /** owner + oldDesc -> super/this constructor adapter. */
    private final Map<String, SuperCtorRule> superCtors = new HashMap<>();
    /** Functional interfaces whose method return type changed: owner + name + old desc -> {new desc, conv owner, conv name} */
    private final Map<String, String[]> samReturns = new HashMap<>();
    private final Map<String, String> samTypes = new HashMap<>();
    private final List<MixinAt> mixinAts = new ArrayList<>();

    /** An injection point that moved: an INVOKE of {@code oldTarget} (ordinal) inside the method is now another call. */
    public record MixinAt(String owner, String name, String oldDesc, String oldTarget, int oldOrdinal, String newTarget, int newOrdinal) {
    }
    /** Methods 1.21.1 made abstract that 1.20.1 addon classes lack: owner, name, desc, helper owner, helper name */
    private final List<String[]> implementRules = new ArrayList<>();
    /**
     * Methods 1.21.1 made final that 1.20.1 addon classes override: owner, name, desc, interface, interface method,
     * super helper owner, super helper name
     */
    private final List<String[]> unfinalRules = new ArrayList<>();
    /**
     * Packages of a mod whose 1.21.1 version keeps its mod id but moved its code: prefix, marker class of the new code.
     * With the marker installed, a class still missing under the prefix belongs to an installed mod (not an absent one).
     */
    private final List<String[]> movedPackages = new ArrayList<>();
    private final List<MixinShape> mixinShapes = new ArrayList<>();

    /**
     * A method whose parameters changed, as mixins see it: injector selectors into it take the new descriptor, and an
     * {@code @Redirect} of a call to it gets a handler bridge with the new parameters, each old one built by {@code args}.
     */
    public record MixinShape(String owner, String name, String oldDesc, String newDesc, List<ArgSource> args) {
    }
    private final List<String[]> bridgeTypes = new ArrayList<>();
    private final List<MixinMove> mixinMoves = new ArrayList<>();
    private final List<MixinCall> mixinCalls = new ArrayList<>();

    /**
     * A method whose code moved to another class and method: a mixin into the old class whose injectors all select the
     * old method targets the new class and method instead (Forge's ForgeGui.renderHelmet is part of Gui.renderCameraOverlays).
     */
    public record MixinMove(String owner, String name, String newOwner, String newName, String newDesc) {
    }

    /**
     * A call that changed shape in one game method (or everywhere when {@code inOwner} is null): an {@code @Redirect} of
     * the old call redirects the new one. {@code args} builds the old call's arguments (receiver first for an instance
     * call) from the new call's ({@code $0} is the new receiver for an instance call); {@code kind} is how the new call
     * is made (virtual, interface or static). In the addon's handler, the old call (the redirected call made after all)
     * becomes the new call, with the arguments the handler passes where they map one to one and the redirected call's
     * own for the rest.
     */
    public record MixinCall(String inOwner, String inName, String owner, String name, String oldDesc, String kind, String newOwner,
                            String newName, String newDesc, List<ArgSource> args) {
    }
    /** Super calls that reach a game method whose 1.21.1 body does more than the 1.20.1 one: owner, name, desc, helper owner, helper name */
    private final List<String[]> superCallRules = new ArrayList<>();
    /** Interfaces an addon class implements directly that are swapped for a runtime adapter interface */
    private final Map<String, String> implementsSwaps = new HashMap<>();
    /** owner + " " + old field descriptor -> field names (empty: every field) that are Holders in 1.21.1. */
    private final Map<String, java.util.Set<String>> unwrap = new HashMap<>();
    /** owner + " " + old field descriptor -> the 1.21.1 field descriptor (a Holder type). */
    private final Map<String, String> unwrapDesc = new HashMap<>();
    /** owner + " " + old field descriptor -> {resolverOwner, resolverName}: the field is a ResourceKey in 1.21.1. */
    private final Map<String, String[]> resolve = new HashMap<>();
    /** owner.name+oldDesc of overrides deliberately not bridged (the 1.21.1 default behaviour is right). */
    private final java.util.Set<String> dropped = new java.util.HashSet<>();
    /** {@code owner.name} of methods whose mixin injections are dropped (the feature is lost, the addon still loads). */
    private final java.util.Set<String> droppedInjections = new java.util.HashSet<>();
    /** {@code owner name desc} of consumer hooks whose overrides get Forge's "last accepted value wins" behaviour. */
    private final List<String[]> collectHooks = new ArrayList<>();
    /** Names of Forge hooks that are never called on NeoForge. */
    private final java.util.Set<String> unused = new java.util.HashSet<>();
    private final List<String> errors = new ArrayList<>();
    private int count;

    private LegacyRules() {
    }

    /** Rule files bundled with the translator, in load order. */
    public static final List<String> BUNDLED = List.of("/neotinkers/bridge/legacy-rules-forge.txt", "/neotinkers/bridge/legacy-rules.txt");

    /** The rules bundled with the translator. */
    public static LegacyRules bundled() {
        LegacyRules r = new LegacyRules();
        for (String file : BUNDLED) {
            try (InputStream in = LegacyRules.class.getResourceAsStream(file)) {
                r.read(Objects.requireNonNull(in, file + " missing"), file.substring(file.lastIndexOf('/') + 1));
            } catch (IOException e) {
                throw new IllegalStateException("could not read the bundled legacy rules " + file, e);
            }
        }
        r.prefixTypes.sort((a, b) -> Integer.compare(b[0].length(), a[0].length()));
        return r;
    }

    public static LegacyRules parse(InputStream in) throws IOException {
        LegacyRules r = new LegacyRules();
        r.read(in, "rules");
        r.prefixTypes.sort((a, b) -> Integer.compare(b[0].length(), a[0].length()));
        return r;
    }

    private void read(InputStream in, String fileName) throws IOException {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            int n = 0;
            while ((line = br.readLine()) != null) {
                n++;
                int hash = line.indexOf('#');
                if (hash >= 0) {
                    line = line.substring(0, hash);
                }
                line = line.strip();
                if (line.isEmpty()) {
                    continue;
                }
                try {
                    add(line.split("\\s+"), n);
                    count++;
                } catch (RuntimeException e) {
                    errors.add(fileName + " line " + n + ": " + e.getMessage() + ": " + line);
                }
            }
        }
    }

    public static LegacyRules parse(String text) {
        try {
            return parse(new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void add(String[] t, int line) {
        switch (t[0]) {
            case "type" -> {
                need(t, 3);
                if (t[1].endsWith("/")) {
                    prefixTypes.add(new String[] {t[1], t[2]});
                } else {
                    exactTypes.put(t[1], t[2]);
                }
            }
            case "field", "method" -> {
                boolean field = t[0].equals("field");
                need(t, 6);
                arrow(t, 4);
                String owner = t[1], name = t[2], desc = t[3];
                MemberRule rule;
                if (t[5].equals("static")) {
                    need(t, 8);
                    // trailing "super": the helper never calls back into the addon, so super calls may use it too;
                    // "super name": super calls use that other helper (same shape), for helpers that would recurse
                    String superName = t.length > 8 && t[8].equals("super") ? (t.length > 9 ? t[9] : t[7]) : null;
                    // trailing descriptor: the helper's own (erased) descriptor, for helpers that take another mod's
                    // objects as Object and reach them reflectively
                    String helperDesc = t.length > 8 && t[8].startsWith("(") ? t[8] : null;
                    rule = new MemberRule(field, owner, name, desc, Action.STATIC, t[6], t[7], helperDesc, superName, line);
                } else if (t.length >= 8) {
                    // new owner, new name and new descriptor given
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, t[5].equals("=") ? owner : t[5], t[6], t[7], null, line);
                } else if (t.length == 7) {
                    // new name and new descriptor
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, owner, t[5], t[6], null, line);
                } else {
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, owner, t[5], null, null, line);
                }
                if (rule.action() == Action.STATIC && rule.anyDesc()) {
                    throw new IllegalArgumentException("a static redirect needs an exact descriptor");
                }
                (field ? fields : methods).computeIfAbsent(name, k -> new ArrayList<>()).add(rule);
            }
            case "new" -> {
                need(t, 7);
                arrow(t, 3);
                if (!t[4].equals("static")) {
                    throw new IllegalArgumentException("expected 'static' after ->");
                }
                // optional trailing factory descriptor, when the factory returns another type (the old class cannot be made)
                String factoryDesc = t.length > 7 && t[7].startsWith("(") ? t[7] : null;
                constructors.computeIfAbsent(t[1], k -> new ArrayList<>())
                        .add(new MemberRule(false, t[1], "<init>", t[2], Action.FACTORY, t[5], t[6], factoryDesc, null, line));
            }
            case "override" -> {
                need(t, 7);
                arrow(t, 4);
                String owner = t[1], name = t[2], oldDesc = t[3], newName = t[5], newDesc = t[6];
                List<ArgSource> args = null, pre = List.of(), superArgs = null;
                String retOwner = null, retName = null, superRetOwner = null, superRetName = null;
                for (int i = 7; i < t.length; i += 2) {
                    need(t, i + 2);
                    switch (t[i]) {
                        case "args" -> args = parseArgs(t[i + 1]);
                        case "pre" -> pre = parseArgs(t[i + 1]);
                        case "superargs" -> superArgs = parseArgs(t[i + 1]);
                        case "ret" -> {
                            if (t[i + 1].startsWith("$")) {
                                // ret $N: the old method returned nothing, the bridge returns its argument N
                                if (!oldDesc.endsWith(")V")) {
                                    throw new IllegalArgumentException("ret $N needs an old method that returns nothing");
                                }
                                retOwner = "$";
                                retName = t[i + 1].substring(1);
                            } else {
                                String[] c = splitConv(t[i + 1]);
                                retOwner = c[0];
                                retName = c[1];
                            }
                        }
                        case "superret" -> {
                            String[] c = splitConv(t[i + 1]);
                            superRetOwner = c[0];
                            superRetName = c[1];
                        }
                        default -> throw new IllegalArgumentException("unknown override option " + t[i]);
                    }
                }
                if (args == null) {
                    int n = Descriptors.argCount(oldDesc);
                    args = new ArrayList<>();
                    for (int i = 0; i < n; i++) {
                        args.add(new ArgSource(i, null, null, null));
                    }
                }
                if (args.size() != Descriptors.argCount(oldDesc)) {
                    throw new IllegalArgumentException("args lists " + args.size() + " sources but the old method takes "
                            + Descriptors.argCount(oldDesc));
                }
                if (superArgs != null && superArgs.size() != Descriptors.argCount(newDesc)) {
                    throw new IllegalArgumentException("superargs lists " + superArgs.size() + " sources but the new method takes "
                            + Descriptors.argCount(newDesc));
                }
                overrides.computeIfAbsent(name + oldDesc, k -> new ArrayList<>())
                        .add(new OverrideRule(owner, name, oldDesc, newName, newDesc, List.copyOf(args), retOwner, retName,
                                List.copyOf(pre), superArgs == null ? null : List.copyOf(superArgs), superRetOwner, superRetName, line));
            }
            case "superctor" -> {
                // superctor <owner> <old desc> -> <new desc> ops op,op,...   (op: swap | dup | dup2 | pop | conv:owner.method:desc)
                need(t, 7);
                arrow(t, 3);
                if (!t[5].equals("ops")) {
                    throw new IllegalArgumentException("expected ops after the new descriptor");
                }
                superCtors.put(t[1] + t[2], new SuperCtorRule(t[1], t[2], t[4], List.of(t[6].split(",")), line));
            }
            case "unwrap" -> {
                // unwrap <owner> <old field desc> [NAME,NAME,... | *] [new holder desc, default Lnet/minecraft/core/Holder;]
                need(t, 3);
                java.util.Set<String> names = unwrap.computeIfAbsent(t[1] + " " + t[2], k -> new java.util.HashSet<>());
                if (t.length > 3 && !t[3].equals("*")) {
                    names.addAll(List.of(t[3].split(",")));
                }
                unwrapDesc.put(t[1] + " " + t[2], t.length > 4 ? t[4] : "Lnet/minecraft/core/Holder;");
            }
            case "resolve" -> {
                // resolve <owner> <old field desc> -> <helperOwner> <helperName>: helper takes the ResourceKey
                need(t, 6);
                arrow(t, 3);
                resolve.put(t[1] + " " + t[2], new String[] {t[4], t[5]});
            }
            case "unused" -> {
                // unused <method name>: a Forge 1.20.1 hook NeoForge never calls, so code in addon overrides of it never runs
                need(t, 2);
                unused.add(t[1]);
            }
            case "dropped" -> {
                // dropped <owner> <name> <old desc>: an override with no 1.21.1 counterpart that is fine to lose
                need(t, 4);
                dropped.add(t[1] + "." + t[2] + t[3]);
            }
            case "collect" -> {
                // collect <owner> <name> <desc>: an override that hands values to a Consumer may call accept more than once,
                // Forge kept the last value, NeoForge throws: the override runs against a collector, the last value goes on
                need(t, 4);
                collectHooks.add(new String[] {t[1], t[2], t[3]});
            }
            case "samret" -> {
                // samret <interface> <name> <old desc> -> <new desc> conv <owner.method>: lambdas implementing the interface
                // get a generated method returning the new type (the old result converted)
                need(t, 8);
                String[] c = splitConv(t[7]);
                samReturns.put(t[1] + "." + t[2] + t[3], new String[] {t[5], c[0], c[1]});
            }
            case "samtype" -> {
                // samtype <interface> <name> <sam desc> -> <legacy interface>: lambdas built for a 1.20.1 functional
                // interface whose method changed shape under the same class name implement a legacy copy of it instead
                need(t, 6);
                arrow(t, 4);
                samTypes.put(t[1] + "." + t[2] + t[3], t[5]);
            }
            case "mixinat" -> {
                // mixinat <owner> <method> <old desc> <old INVOKE target> <ordinal> -> <new INVOKE target> <ordinal>
                need(t, 9);
                arrow(t, 6);
                mixinAts.add(new MixinAt(t[1], t[2], t[3], t[4], Integer.parseInt(t[5]), t[7], Integer.parseInt(t[8])));
            }
            case "implement" -> {
                // implement <owner> <name> <desc> -> static <helper owner> <helper name>: a concrete addon subclass of owner
                // that has no such method gets one calling helper(this, args...)
                // optional "if <old name> <old desc>": only for classes that declare that 1.20.1 method
                // optional trailing helper descriptor "(Ljava/lang/Object;)..." for helpers that reach another mod's types reflectively
                need(t, 8);
                String ifName = t.length >= 11 && t[8].equals("if") ? t[9] : null;
                String ifDesc = ifName != null ? t[10] : null;
                int descAt = ifName != null ? 11 : 8;
                String helperDesc = t.length > descAt && t[descAt].startsWith("(") ? t[descAt] : null;
                implementRules.add(new String[] {t[1], t[2], t[3], t[6], t[7], ifName, ifDesc, helperDesc});
            }
            case "implements" -> {
                // implements <old interface> -> <adapter interface>: an addon class implementing the interface directly
                // implements the adapter instead (it extends the interface and adds the 1.21.1 methods as defaults over
                // the 1.20.1 ones the class still has)
                need(t, 4);
                implementsSwaps.put(t[1], t[3]);
            }
            case "mixinshape" -> {
                // mixinshape <owner> <name> <oldDesc> -> <newDesc> args <sources for the old arguments, from the new ones>
                need(t, 8);
                if (!t[6].equals("args")) {
                    throw new IllegalArgumentException("mixinshape needs 'args <sources>'");
                }
                List<ArgSource> a = parseArgs(t[7]);
                if (a.size() != Descriptors.argCount(t[3])) {
                    throw new IllegalArgumentException("mixinshape args lists " + a.size() + " sources but the old method takes " + Descriptors.argCount(t[3]));
                }
                mixinShapes.add(new MixinShape(t[1], t[2], t[3], t[5], List.copyOf(a)));
            }
            case "mixinmove" -> {
                // mixinmove <owner> <name> -> <new owner> <new name> <new desc>
                need(t, 7);
                arrow(t, 3);
                mixinMoves.add(new MixinMove(t[1], t[2], t[4], t[5], t[6]));
            }
            case "mixincall" -> {
                // mixincall [in <owner> <method>] <owner> <name> <oldDesc> -> <virtual|interface|static> <new owner> <new name>
                // <new desc> args <sources>
                int o = t.length > 1 && t[1].equals("in") ? 3 : 0;
                need(t, 11 + o);
                arrow(t, 4 + o);
                if (!t[9 + o].equals("args") || !Set.of("virtual", "interface", "static").contains(t[5 + o])) {
                    throw new IllegalArgumentException("mixincall needs '-> <virtual|interface|static> <owner> <name> <desc> args <sources>'");
                }
                mixinCalls.add(new MixinCall(o > 0 ? t[2] : null, o > 0 ? t[3] : null, t[1 + o], t[2 + o], t[3 + o], t[5 + o], t[6 + o],
                        t[7 + o], t[8 + o], List.copyOf(parseArgs(t[10 + o]))));
            }
            case "unfinal" -> {
                // unfinal <owner> <name> <desc> -> <interface> <interface method> super <helper owner> <helper name>: an addon
                // override of a method 1.21.1 made final is renamed to the interface method (the runtime calls it from the
                // final method); super calls that reach the game's method call the helper (owner, args...) instead
                need(t, 10);
                if (!t[7].equals("super")) {
                    throw new IllegalArgumentException("unfinal needs 'super <helper owner> <helper name>'");
                }
                unfinalRules.add(new String[] {t[1], t[2], t[3], t[5], t[6], t[8], t[9]});
            }
            case "supercall" -> {
                // supercall <owner> <name> <desc> -> static <helper owner> <helper name>: an addon super call that reaches the
                // owner's own method (no addon or game subclass in between overrides it) calls helper(this, args...) instead
                need(t, 8);
                superCallRules.add(new String[] {t[1], t[2], t[3], t[6], t[7]});
            }
            case "bridgetype" -> {
                // bridgetype <supertype> <old type> -> <new type>: the compiler's generic bridge methods in addon classes
                // below the supertype take the new type where they took the old one (a generic bound the bridge replaced:
                // Forge's IIngredientSerializer<T extends Ingredient> serializes the bridge's own ingredient class now)
                need(t, 5);
                arrow(t, 3);
                bridgeTypes.add(new String[] {t[1], t[2], t[4]});
            }
            case "moved" -> {
                need(t, 3);
                if (!t[1].endsWith("/")) {
                    throw new IllegalArgumentException("a moved package ends with /");
                }
                movedPackages.add(new String[] {t[1], t[2]});
            }
            case "dropinject" -> {
                // dropinject <owner> <method name>: mixin injections into a method 1.21.1 no longer has are removed
                need(t, 3);
                droppedInjections.add(t[1] + "." + t[2]);
            }
            default -> throw new IllegalArgumentException("unknown rule kind " + t[0]);
        }
    }

    private static List<ArgSource> parseArgs(String spec) {
        List<ArgSource> out = new ArrayList<>();
        if (spec.equals("-")) {
            return out;
        }
        for (String a : spec.split(",")) {
            if (a.equals("null")) {
                out.add(new ArgSource(-1, null, null, "null"));
            } else if (a.startsWith("$")) {
                int colon = a.indexOf(':');
                int idx = Integer.parseInt(a.substring(1, colon < 0 ? a.length() : colon));
                if (colon < 0) {
                    out.add(new ArgSource(idx, null, null, null));
                } else {
                    String[] c = splitConv(a.substring(colon + 1));
                    out.add(new ArgSource(idx, c[0], c[1], null));
                }
            } else if (a.startsWith("this:")) {
                // the object the method runs on, converted by a helper taking it as Object (its ServerLevel...)
                String[] c = splitConv(a.substring("this:".length()));
                out.add(new ArgSource(ArgSource.THIS, c[0], c[1], null));
            } else if (a.endsWith("()")) {
                String[] c = splitConv(a.substring(0, a.length() - 2));
                out.add(new ArgSource(-1, c[0], c[1], null));
            } else {
                throw new IllegalArgumentException("bad argument source " + a);
            }
        }
        return out;
    }

    /** {@code pkg/Owner.method} to {owner, method}. */
    private static String[] splitConv(String s) {
        int dot = s.lastIndexOf('.');
        if (dot <= 0) {
            throw new IllegalArgumentException("converter must be owner.method: " + s);
        }
        return new String[] {s.substring(0, dot), s.substring(dot + 1)};
    }

    private static void need(String[] t, int n) {
        if (t.length < n) {
            throw new IllegalArgumentException("too few fields");
        }
    }

    private static void arrow(String[] t, int i) {
        if (!t[i].equals("->")) {
            throw new IllegalArgumentException("expected -> as field " + (i + 1));
        }
    }

    /* Queries */

    /** Final name of a type, or the name itself. Inner classes follow a renamed outer class. */
    public String mapType(String internalName) {
        String exact = exactTypes.get(internalName);
        if (exact != null) {
            return exact;
        }
        int dollar = internalName.indexOf('$');
        if (dollar > 0) {
            String outer = exactTypes.get(internalName.substring(0, dollar));
            if (outer != null) {
                return outer + internalName.substring(dollar);
            }
        }
        for (String[] p : prefixTypes) {
            if (internalName.startsWith(p[0])) {
                return p[1] + internalName.substring(p[0].length());
            }
        }
        return internalName;
    }

    /** A field or method descriptor with every type mapped to its final name. */
    public String mapDesc(String desc) {
        org.objectweb.asm.Type t = org.objectweb.asm.Type.getType(desc);
        if (t.getSort() == org.objectweb.asm.Type.METHOD) {
            StringBuilder sb = new StringBuilder("(");
            for (org.objectweb.asm.Type a : t.getArgumentTypes()) {
                sb.append(mapDesc(a.getDescriptor()));
            }
            return sb.append(')').append(mapDesc(t.getReturnType().getDescriptor())).toString();
        }
        if (t.getSort() == org.objectweb.asm.Type.ARRAY) {
            return "[".repeat(t.getDimensions()) + mapDesc(t.getElementType().getDescriptor());
        }
        if (t.getSort() == org.objectweb.asm.Type.OBJECT) {
            return "L" + mapType(t.getInternalName()) + ";";
        }
        return desc;
    }

    public List<MemberRule> methodRules(String name) {
        return methods.getOrDefault(name, Collections.emptyList());
    }

    public List<MemberRule> fieldRules(String name) {
        return fields.getOrDefault(name, Collections.emptyList());
    }

    /**
     * Whether a missing class belongs to a mod that is installed but moved its code (a {@code moved} rule whose marker
     * class the target has): code the addon guards behind that mod's id runs, so the class is not optional.
     */
    public boolean isMovedAway(String owner, java.util.function.Predicate<String> targetHas) {
        for (String[] m : movedPackages) {
            if (owner.startsWith(m[0]) && targetHas.test(m[1])) {
                return true;
            }
        }
        return false;
    }

    public List<MemberRule> constructorRules(String owner) {
        return constructors.getOrDefault(owner, Collections.emptyList());
    }

    public SuperCtorRule superCtorRule(String owner, String oldDesc) {
        return superCtors.get(owner + oldDesc);
    }

    public List<OverrideRule> overrideRules(String nameAndOldDesc) {
        return overrides.getOrDefault(nameAndOldDesc, Collections.emptyList());
    }

    /** Override rules for methods of that name, any old descriptor. */
    public List<OverrideRule> overrideRulesNamed(String name) {
        List<OverrideRule> out = new ArrayList<>();
        for (Map.Entry<String, List<OverrideRule>> e : overrides.entrySet()) {
            if (e.getKey().startsWith(name + "(")) {
                out.addAll(e.getValue());
            }
        }
        return out;
    }

    /** True when the static field {@code owner.name} with old descriptor {@code desc} is a Holder in 1.21.1. */
    public boolean unwraps(String owner, String name, String desc) {
        java.util.Set<String> names = unwrap.get(owner + " " + desc);
        return names != null && (names.isEmpty() || names.contains(name));
    }

    /** The 1.21.1 descriptor of an unwrapped field. */
    public String unwrapDesc(String owner, String desc) {
        return unwrapDesc.getOrDefault(owner + " " + desc, "Lnet/minecraft/core/Holder;");
    }

    /** {resolverOwner, resolverName} when static fields of {@code owner} with old descriptor {@code desc} are ResourceKeys now. */
    public String[] resolver(String owner, String desc) {
        return resolve.get(owner + " " + desc);
    }

    /** True when code in a method of this name never runs (an override of a Forge hook NeoForge does not call). */
    public boolean isUnusedHook(String methodName) {
        return unused.contains(methodName);
    }

    /** True when a lost override {@code name + finalDesc} is one a {@code dropped} rule says is fine to lose. */
    public boolean isDroppedOverride(String nameAndFinalDesc) {
        for (String d : dropped) {
            int dot = d.lastIndexOf('.', d.indexOf('('));
            String nd = d.substring(dot + 1);
            int paren = nd.indexOf('(');
            if ((nd.substring(0, paren) + mapDesc(nd.substring(paren))).equals(nameAndFinalDesc)) {
                return true;
            }
        }
        return false;
    }

    /** Old overrides (final owner names are not used: {@code owner.name+desc} as written in the rule). */
    public java.util.Set<String> droppedOverrides() {
        return java.util.Collections.unmodifiableSet(dropped);
    }

    public List<String[]> collectHooks() {
        return Collections.unmodifiableList(collectHooks);
    }

    /** True when injections into {@code owner.name} are to be dropped (owner as the addon names it). */
    public boolean isDroppedInjection(String owner, String name) {
        return droppedInjections.contains(owner + "." + name);
    }

    /** {new desc, conv owner, conv name} for a lambda of the interface with that method, or null */
    /** the legacy interface a lambda for {@code iface.name desc} implements instead, or null */
    public String samType(String iface, String name, String desc) {
        return samTypes.get(iface + "." + name + desc);
    }

    /** the moved injection point for an INVOKE at in the method, or null */
    public MixinAt mixinAt(String owner, String name, String desc, String target, int ordinal) {
        for (MixinAt a : mixinAts) {
            if (a.owner().equals(owner) && a.name().equals(name) && (desc == null || a.oldDesc().equals(desc))
                    && a.oldTarget().equals(target) && a.oldOrdinal() == ordinal) {
                return a;
            }
        }
        return null;
    }

    public String[] samReturn(String iface, String name, String desc) {
        return samReturns.get(iface + "." + name + desc);
    }

    public List<String[]> implementRules() {
        return implementRules;
    }

    public List<String[]> superCallRules() {
        return superCallRules;
    }

    public MixinShape mixinShape(String owner, String name, String desc) {
        for (MixinShape m : mixinShapes) {
            if (m.name().equals(name) && m.oldDesc().equals(desc) && (m.owner().equals(owner) || mapType(m.owner()).equals(mapType(owner)))) {
                return m;
            }
        }
        return null;
    }

    public MixinMove mixinMove(String owner, String name) {
        for (MixinMove m : mixinMoves) {
            if (m.name().equals(name) && (m.owner().equals(owner) || mapType(m.owner()).equals(mapType(owner)))) {
                return m;
            }
        }
        return null;
    }

    /** The changed call redirected inside {@code inOwner.inName} (owner and name of the method the mixin injects into). */
    public MixinCall mixinCall(String inOwner, String inName, String owner, String name, String desc) {
        for (MixinCall m : mixinCalls) {
            if (m.name().equals(name) && m.oldDesc().equals(desc) && (m.owner().equals(owner) || mapType(m.owner()).equals(mapType(owner)))
                    && (m.inOwner() == null || (m.inName().equals(inName) && (m.inOwner().equals(inOwner) || mapType(m.inOwner()).equals(mapType(inOwner)))))) {
                return m;
            }
        }
        return null;
    }

    /** {supertype, old type, new type} for generic bridge methods */
    public List<String[]> bridgeTypes() {
        return bridgeTypes;
    }

    public List<String[]> unfinalRules() {
        return unfinalRules;
    }

    /** Adapter interface for an interface an addon class implements directly, or null */
    public String implementsSwap(String iface) {
        return implementsSwaps.get(iface);
    }

    public boolean hasOverrides() {
        return !overrides.isEmpty();
    }

    public List<String> errors() {
        return Collections.unmodifiableList(errors);
    }

    public int size() {
        return count;
    }
}
