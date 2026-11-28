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
                             String newName, String newDesc, int line) {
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
    }

    /**
     * An addon method overriding {@code owner.name oldDesc} also gets a bridge with {@code newName newDesc} that
     * converts its arguments and calls the old method. Super calls to the old member are bridged the same way.
     *
     * @param args    one source per old argument
     * @param retOwner converter for the return value (old to new), null for identity
     */
    public record OverrideRule(String owner, String name, String oldDesc, String newName, String newDesc, List<ArgSource> args,
                               String retOwner, String retName, int line) {
    }

    private final Map<String, String> exactTypes = new LinkedHashMap<>();
    private final List<String[]> prefixTypes = new ArrayList<>();
    /** name -> rules with that member name (any owner). */
    private final Map<String, List<MemberRule>> methods = new HashMap<>();
    private final Map<String, List<MemberRule>> fields = new HashMap<>();
    private final Map<String, List<MemberRule>> constructors = new HashMap<>();
    private final Map<String, List<OverrideRule>> overrides = new HashMap<>();
    /** owner -> old field descriptors whose static fields are Holders in 1.21.1 (read and unwrap with value()). */
    private final Map<String, java.util.Set<String>> unwrap = new HashMap<>();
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
                    rule = new MemberRule(field, owner, name, desc, Action.STATIC, t[6], t[7], null, line);
                } else if (t.length >= 8) {
                    // new owner, new name and new descriptor given
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, t[5].equals("=") ? owner : t[5], t[6], t[7], line);
                } else if (t.length == 7) {
                    // new name and new descriptor
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, owner, t[5], t[6], line);
                } else {
                    rule = new MemberRule(field, owner, name, desc, Action.RENAME, owner, t[5], null, line);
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
                constructors.computeIfAbsent(t[1], k -> new ArrayList<>())
                        .add(new MemberRule(false, t[1], "<init>", t[2], Action.FACTORY, t[5], t[6], null, line));
            }
            case "override" -> {
                need(t, 7);
                arrow(t, 4);
                String owner = t[1], name = t[2], oldDesc = t[3], newName = t[5], newDesc = t[6];
                List<ArgSource> args = null;
                String retOwner = null, retName = null;
                for (int i = 7; i < t.length; i += 2) {
                    need(t, i + 2);
                    if (t[i].equals("args")) {
                        args = parseArgs(t[i + 1]);
                    } else if (t[i].equals("ret")) {
                        String[] c = splitConv(t[i + 1]);
                        retOwner = c[0];
                        retName = c[1];
                    } else {
                        throw new IllegalArgumentException("unknown override option " + t[i]);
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
                overrides.computeIfAbsent(name + oldDesc, k -> new ArrayList<>())
                        .add(new OverrideRule(owner, name, oldDesc, newName, newDesc, List.copyOf(args), retOwner, retName, line));
            }
            case "unwrap" -> {
                need(t, 3);
                unwrap.computeIfAbsent(t[1], k -> new java.util.HashSet<>()).add(t[2]);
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

    public List<MemberRule> constructorRules(String owner) {
        return constructors.getOrDefault(owner, Collections.emptyList());
    }

    public List<OverrideRule> overrideRules(String nameAndOldDesc) {
        return overrides.getOrDefault(nameAndOldDesc, Collections.emptyList());
    }

    /** True when static fields of {@code owner} with old descriptor {@code desc} are Holders in 1.21.1. */
    public boolean unwraps(String owner, String desc) {
        java.util.Set<String> d = unwrap.get(owner);
        return d != null && d.contains(desc);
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
