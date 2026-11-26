package neotinkers.bridge.translator;

import neotinkers.bridge.translator.AddonReport.CategoryCount;
import neotinkers.bridge.translator.AddonReport.TinkersDependency;
import neotinkers.bridge.translator.classify.Classifier;
import neotinkers.bridge.translator.classify.SurveyScan;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.jar.ModsToml;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.MetadataTranslator;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.remap.AddonRemapper;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.RefCategory;
import neotinkers.bridge.translator.verify.TargetClasspath;
import neotinkers.bridge.translator.verify.UnresolvedRef;
import neotinkers.bridge.translator.verify.Verifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Facade of the translation engine: remap, translate metadata and data, verify and classify one addon.
 * Holds no global state; the mapping table, target classpath and versions are injected, so the P2 loader shell
 * can build one per game launch (and the CLI one per run).
 */
public final class AddonChecker {
    /** Mod ids whose dependency is implied by the platform. */
    private static final Set<String> PLATFORM = Set.of("forge", "minecraft", "tconstruct", "mantle", "neoforge", "java");

    private final SrgTable table;
    private final TargetClasspath target;
    private final TargetVersions versions;
    private final Verifier verifier;
    private final AddonRemapper remapper;
    private final MetadataTranslator metadata = new MetadataTranslator();
    private final DataTranslator data = new DataTranslator();

    public AddonChecker(SrgTable table, TargetClasspath target, TargetVersions versions) {
        this.table = table;
        this.target = target;
        this.versions = versions;
        this.verifier = new Verifier(target);
        this.remapper = new AddonRemapper(table);
    }

    public SrgTable table() {
        return table;
    }

    /** Checks a batch; mod ids provided by Tinkers addons in the batch count for transitive dependencies. */
    public List<AddonReport> checkAll(List<JarModel> jars) {
        Set<String> addonIds = new HashSet<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (JarModel j : jars) {
                if (!addonIds.containsAll(j.modIds()) && declaredKind(j, addonIds).isAddon()) {
                    grew |= addonIds.addAll(j.modIds());
                }
            }
        }
        List<AddonReport> out = new ArrayList<>();
        for (JarModel j : jars) {
            out.add(check(j, addonIds));
        }
        return out;
    }

    /** Checks one jar. {@code addonModIds}: mod ids known to be Tinkers addons (for transitive dependencies). */
    public AddonReport check(JarModel jar, Set<String> addonModIds) {
        List<String> errors = new ArrayList<>();
        Map<String, byte[]> originals = new LinkedHashMap<>();
        for (String e : jar.classEntries()) {
            originals.put(e, jar.entry(e));
        }
        SurveyScan scan = SurveyScan.scan(originals);
        errors.addAll(scan.errors());
        TinkersDependency dep = declaredKind(jar, addonModIds);
        if (dep == TinkersDependency.NONE && scan.count("tconstruct") > 0) {
            // a jar that requires some other mod and only touches Tinkers on the side is that mod's addon
            dep = requiresOtherMod(jar) ? TinkersDependency.OPTIONAL : TinkersDependency.UNDECLARED;
        }
        Classifier.TierResult tier = Classifier.tier(jar, scan);

        AddonRemapper.Result remapped = remapper.remap(jar);
        errors.addAll(remapped.errors());
        Verifier.Result v = verifier.verify(jar, remapped);
        MetadataTranslator.Result meta = metadata.translate(jar, versions);
        DataTranslator.Result dataResult = data.translate(jar);

        List<String> required = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        String tcRange = null, mantleRange = null;
        ModsToml toml = jar.modsToml();
        if (toml != null) {
            for (ModsToml.Dependency d : toml.dependencies()) {
                String id = d.modId();
                if (id == null) {
                    continue;
                }
                if (id.equals("tconstruct") && tcRange == null) {
                    tcRange = d.versionRange();
                }
                if (id.equals("mantle") && mantleRange == null) {
                    mantleRange = d.versionRange();
                }
                if (d.required() && !PLATFORM.contains(id) && !jar.modIds().contains(id) && !required.contains(id)) {
                    required.add(id);
                    if (!target.hasMod(id)) {
                        missing.add(id);
                    }
                }
            }
        }
        List<String> loaderLevel = loaderLevelCode(remapped, scan);
        Classifier.VerdictResult verdict = Classifier.verdict(dep.isAddon(), v, missing, dataResult.stats().untranslatableFiles(), loaderLevel);

        List<DataTranslator.Issue> warnings = new ArrayList<>();
        for (DataTranslator.Issue i : dataResult.issues()) {
            if (i.severity() == DataTranslator.Severity.WARNING) {
                warnings.add(i);
            }
        }
        AddonReport.DataSummary ds = new AddonReport.DataSummary(dataResult.stats(), dataResult.untranslatable(), warnings.size(),
                warnings.subList(0, Math.min(20, warnings.size())));

        List<AddonReport.NestedJarInfo> nested = new ArrayList<>();
        for (JarModel.NestedJar nj : jar.nestedJars()) {
            nested.add(new AddonReport.NestedJarInfo(nj.path(), nj.identifier(), nj.isForgeMod(),
                    nj.model() == null ? List.of() : nj.model().modIds(), nj.model() == null ? 0 : nj.model().classEntries().size(), nj.error()));
        }
        int at = jar.accessTransformer() == null ? 0 : jar.accessTransformer().size();
        AddonReport.Stats stats = new AddonReport.Stats(jar.classCountRaw(), jar.dataFiles().size(), jar.assetFiles().size(),
                scan.mixinClasses(), jar.mixinConfigNames().size(), at, v.datagenClasses(), v.datagenMethods(),
                remapped.memberRenames(), remapped.stringRenames(), remapped.refmapRenames(), remapped.atRenames(),
                v.checkedRefs(), jar.services(), jar.hasCoremods());

        return new AddonReport(jar.fileName(), jar.sha256(), jar.modIds(), jar.modsTomlError(), dep, tcRange, mantleRange,
                required, missing, tier.tier(), tier.reasons(), tier.dKind(), tier.tierWithoutMixinAt(),
                verdict.verdict(), verdict.reasons(), verdict.shimsNeeded(), counts(v), stats, v.refs(), v.mixins(), v.ats(),
                ds, meta.toml(), meta.notes(), nested, loaderLevel, errors);
    }

    /** Supertypes that mean the jar hooks the loader or transforms classes itself (needs the boot layer, not a mod). */
    private static final Set<String> LOADER_LEVEL = Set.of(
            "cpw/mods/modlauncher/serviceapi/ILaunchPluginService", "cpw/mods/modlauncher/api/ITransformationService",
            "cpw/mods/modlauncher/api/ITransformer", "java/lang/instrument/ClassFileTransformer",
            "net/minecraftforge/forgespi/locating/IModLocator", "net/minecraftforge/forgespi/locating/IDependencyLocator",
            "net/minecraftforge/forgespi/language/IModLanguageProvider");

    private static List<String> loaderLevelCode(AddonRemapper.Result remapped, SurveyScan scan) {
        List<String> out = new ArrayList<>();
        for (neotinkers.bridge.translator.remap.RemappedClass rc : remapped.classes().values()) {
            List<String> supers = new ArrayList<>(rc.node().interfaces);
            if (rc.node().superName != null) {
                supers.add(rc.node().superName);
            }
            for (String s : supers) {
                if (LOADER_LEVEL.contains(s)) {
                    out.add(rc.name() + " implements " + s);
                }
            }
        }
        if (scan.uses("java/lang/instrument/Instrumentation")) {
            out.add("uses java.lang.instrument.Instrumentation (Java agent)");
        }
        return out;
    }

    private static TinkersDependency declaredKind(JarModel jar, Set<String> addonIds) {
        if (jar.modIds().contains("tconstruct") || jar.modIds().contains("mantle")) {
            return TinkersDependency.PROVIDES;
        }
        ModsToml t = jar.modsToml();
        if (t == null) {
            return TinkersDependency.NONE;
        }
        for (ModsToml.Dependency d : t.dependencies()) {
            if ("tconstruct".equals(d.modId())) {
                return d.required() ? TinkersDependency.REQUIRED : TinkersDependency.OPTIONAL;
            }
        }
        for (ModsToml.Dependency d : t.dependencies()) {
            if (d.required() && d.modId() != null && addonIds.contains(d.modId()) && !jar.modIds().contains(d.modId())) {
                return TinkersDependency.TRANSITIVE;
            }
        }
        for (ModsToml.Dependency d : t.dependencies()) {
            if ("mantle".equals(d.modId()) && d.required()) {
                return TinkersDependency.REQUIRED_MANTLE;
            }
        }
        return TinkersDependency.NONE;
    }

    private static boolean requiresOtherMod(JarModel jar) {
        ModsToml t = jar.modsToml();
        if (t == null) {
            return false;
        }
        for (ModsToml.Dependency d : t.dependencies()) {
            if (d.required() && d.modId() != null && !PLATFORM.contains(d.modId()) && !jar.modIds().contains(d.modId())) {
                return true;
            }
        }
        return false;
    }

    private static AddonReport.Counts counts(Verifier.Result v) {
        Map<String, int[]> rt = new LinkedHashMap<>();
        Map<String, int[]> dg = new LinkedHashMap<>();
        for (RefCategory c : RefCategory.values()) {
            rt.put(c.letter(), new int[3]);
            dg.put(c.letter(), new int[3]);
        }
        for (UnresolvedRef r : v.refs()) {
            int[] slot = (r.runtime() ? rt : dg).get(r.category().letter());
            if (r.isMember()) {
                slot[0]++;
            } else if (r.refType().equals("class")) {
                slot[1]++;
            } else {
                slot[2]++;
            }
        }
        int fatal = 0, silent = 0;
        for (MixinIssue m : v.mixins()) {
            if (m.severity() == MixinIssue.Severity.FATAL) {
                fatal++;
            } else if (m.severity() == MixinIssue.Severity.SILENT) {
                silent++;
            }
        }
        return new AddonReport.Counts(toCounts(rt), toCounts(dg), fatal, silent, v.ats().size());
    }

    private static Map<String, CategoryCount> toCounts(Map<String, int[]> m) {
        Map<String, CategoryCount> out = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> e : m.entrySet()) {
            out.put(e.getKey(), new CategoryCount(e.getValue()[0], e.getValue()[1], e.getValue()[2]));
        }
        return out;
    }

    /** Remaps and translates without verifying (the P2 bridge writes this to its cache). */
    public JarTranslator.TranslatedJar translate(JarModel jar) {
        return translate(jar, JarTranslator.Options.DEFAULT);
    }

    public JarTranslator.TranslatedJar translate(JarModel jar, JarTranslator.Options options) {
        return new JarTranslator(remapper, metadata, data).translate(jar, versions, options);
    }
}
