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

        LegacyTranslator legacy = new LegacyTranslator(rules, LegacyTranslator.nodes(target::get));
        LegacyTranslator.Result classes = legacy.translate(remapped.classes());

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
                entries.put(name, mapTypesInText(new String(e.getValue(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
            } else if (name.equals(JarModel.AT_PATH)) {
                entries.put(name, mapTypesInText(new String(e.getValue(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
            } else {
                entries.put(name, e.getValue());
            }
        }
        for (Map.Entry<String, byte[]> e : classes.classes().entrySet()) {
            entries.put(e.getKey() + ".class", e.getValue());
        }
        JarTranslator.TranslatedJar out = new JarTranslator.TranslatedJar(entries, p2.notes(), p2.dropped(), p2.data());

        // verify, and scope every issue: in game, data generation only, or an integration with a missing mod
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
        List<FinalVerifier.Issue> runtime = new ArrayList<>();
        Set<String> optional = new TreeSet<>();
        int datagenCount = 0;
        int clientOnly = 0;
        for (FinalVerifier.Issue i : FinalVerifier.verify(classes.classes(), target, srg)) {
            if (rules.isUnusedHook(i.method())) {
                continue;
            }
            if (i.kind() == FinalVerifier.Kind.LOST_OVERRIDE
                    && rules.isDroppedOverride(i.ref().substring(i.ref().lastIndexOf('.', i.ref().indexOf('(')) + 1))) {
                continue;
            }
            switch (FinalVerifier.scope(i, datagen::isDatagen, classes.classes()::containsKey)) {
                case DATAGEN -> datagenCount++;
                case OPTIONAL_MOD -> optional.add(namespace(i));
                case CLIENT_ONLY -> clientOnly++;
                case RUNTIME -> runtime.add(i);
            }
        }
        return new Result(out, runtime, datagenCount, optional, classes.counts(), classes.problems(), droppedNested);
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
    private static String namespace(FinalVerifier.Issue i) {
        String ref = i.ref();
        String owner = i.kind() == FinalVerifier.Kind.MISSING_CLASS ? ref : ref.substring(0, Math.max(0, ref.indexOf('.')));
        String[] parts = owner.split("/");
        return parts.length >= 2 ? parts[0] + "/" + parts[1] : owner;
    }
}
