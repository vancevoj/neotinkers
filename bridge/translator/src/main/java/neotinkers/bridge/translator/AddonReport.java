package neotinkers.bridge.translator;

import neotinkers.bridge.translator.classify.Classifier;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.verify.AtIssue;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.UnresolvedRef;

import java.util.List;
import java.util.Map;

/**
 * Everything the checker knows about one addon jar. Plain records, serialisable with Gson as is.
 * Lists are complete (front ends decide how much to show).
 */
public record AddonReport(
        String file,
        String sha256,
        List<String> modIds,
        String modsTomlError,
        TinkersDependency tinkersDependency,
        String tconstructRange,
        String mantleRange,
        List<String> requiredMods,
        List<String> missingMods,
        Classifier.Tier tier,
        List<String> tierReasons,
        String dKind,
        Classifier.Tier tierWithoutMixinAt,
        Classifier.Verdict verdict,
        List<String> verdictReasons,
        Map<String, Integer> shimsNeeded,
        Counts counts,
        Stats stats,
        List<UnresolvedRef> unresolved,
        List<MixinIssue> mixinIssues,
        List<AtIssue> atIssues,
        DataSummary data,
        String neoforgeModsToml,
        List<String> metadataNotes,
        List<NestedJarInfo> jarJar,
        List<String> loaderLevelCode,
        List<String> errors) {

    /** How the jar relates to Tinkers' Construct (survey {@code dep_kind}). */
    public enum TinkersDependency {
        /** declares a mandatory tconstruct dependency */
        REQUIRED,
        /** requires a mod that itself requires tconstruct (e.g. a Tinkers' Advanced module) */
        TRANSITIVE,
        /** uses Tinkers classes without declaring the dependency, and requires no other mod */
        UNDECLARED,
        /** requires Neo Mantle only (the plan's bridge also claims Mantle addons) */
        REQUIRED_MANTLE,
        /** optional tconstruct dependency or optional integration in another mod's addon */
        OPTIONAL,
        NONE,
        /** the jar is Tinkers or Mantle itself */
        PROVIDES;

        public boolean isAddon() {
            return this == REQUIRED || this == TRANSITIVE || this == UNDECLARED || this == REQUIRED_MANTLE;
        }
    }

    /** Distinct unresolved references per category letter, split into runtime and datagen-only. */
    public record Counts(Map<String, CategoryCount> runtime, Map<String, CategoryCount> datagenOnly,
                         int mixinFatal, int mixinSilent, int atMissing) {
    }

    /**
     * @param members    method and field references (the survey's unit)
     * @param classes    plain class references (new, casts, instanceof, ldc, catch)
     * @param structural missing supertypes, unimplemented abstract methods, lost overrides
     */
    public record CategoryCount(int members, int classes, int structural) {
        public int total() {
            return members + classes + structural;
        }
    }

    public record Stats(int classes, int dataFiles, int assetFiles, int mixinClasses, int mixinConfigs, int atEntries,
                        int datagenClasses, int datagenMethods, int memberRenames, int stringRenames, int refmapRenames,
                        int atRenames, int checkedRefs, Map<String, List<String>> services, boolean coremods) {
    }

    public record DataSummary(DataTranslator.Stats stats, List<DataTranslator.Issue> untranslatable, int warnings,
                              List<DataTranslator.Issue> warningSample) {
    }

    public record NestedJarInfo(String path, String identifier, boolean forgeMod, List<String> modIds, int classes, String error) {
    }
}
