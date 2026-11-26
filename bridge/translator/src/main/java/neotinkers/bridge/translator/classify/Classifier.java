package neotinkers.bridge.translator.classify;

import neotinkers.bridge.translator.jar.JarModel;
import neotinkers.bridge.translator.verify.ForgeCoverage;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.RefCategory;
import neotinkers.bridge.translator.verify.UnresolvedRef;
import neotinkers.bridge.translator.verify.Verifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Survey compatible tiers plus the bridge verdict. */
public final class Classifier {
    /** Survey tier: A data only, B simple Java, C capabilities/network/client heavy, D mixins, ATs or coremods. */
    public enum Tier { A, B, C, D }

    public enum Verdict {
        /** Runs after remap + metadata + data translation alone. */
        WORKS_AS_IS,
        /** Only Forge API gaps remain, served by the planned Forge emulation (listed). */
        NEEDS_SHIMS,
        /** Unresolvable Minecraft or Tinkers references on runtime paths, or mixins that cannot apply. */
        PROVEN_BROKEN,
        /** Requires another Forge 1.20.1 mod that is not present. */
        NEEDS_OTHER_MOD,
        /** Not a Tinkers addon (the bridge leaves it to NeoForge). */
        NOT_AN_ADDON
    }

    public record TierResult(Tier tier, List<String> reasons, String dKind, Tier tierWithoutMixinAt) {
    }

    private static final String[] FORGE_NETWORK = {
        "net/minecraftforge/network/simple/SimpleChannel", "net/minecraftforge/network/NetworkRegistry",
        "net/minecraftforge/network/NetworkEvent", "net/minecraftforge/network/PacketDistributor"
    };

    private Classifier() {
    }

    /** Tier rules of the survey ({@code aggregate.py tier()}), first match wins. */
    public static TierResult tier(JarModel jar, SurveyScan scan) {
        List<String> d = new ArrayList<>();
        if (scan.mixinClasses() > 0) {
            StringBuilder sb = new StringBuilder("mixins(");
            int i = 0;
            for (Map.Entry<String, Integer> e : scan.mixinTargetsByNamespace().entrySet()) {
                sb.append(i++ == 0 ? "" : ",").append(e.getKey()).append(':').append(e.getValue());
            }
            d.add(sb.append(')').toString());
        }
        int at = jar.accessTransformer() == null ? 0 : jar.accessTransformer().size();
        if (at > 0) {
            d.add("AT:" + at);
        }
        if (jar.hasCoremods()) {
            d.add("coremods");
        }
        TierResult base = baseTier(jar, scan);
        if (d.isEmpty()) {
            return new TierResult(base.tier(), base.reasons(), "", base.tier());
        }
        Set<String> t = scan.mixinTargetsByNamespace().keySet();
        String kind;
        if (scan.mixinClasses() == 0) {
            kind = "AT only";
        } else if (Set.of("tconstruct", "mantle").containsAll(t)) {
            kind = "mixins into Tinkers/Mantle only";
        } else if (Set.of("other").containsAll(t)) {
            kind = "mixins into other mods only";
        } else if (Set.of("other", "tconstruct", "mantle").containsAll(t)) {
            kind = "mixins into Tinkers + other mods";
        } else {
            kind = "mixins into Minecraft/Forge";
        }
        return new TierResult(Tier.D, d, kind, base.tier());
    }

    private static TierResult baseTier(JarModel jar, SurveyScan scan) {
        int client = scan.clientClasses();
        List<String> c = new ArrayList<>();
        boolean config = scan.uses("net/minecraftforge/common/ForgeConfigSpec", "net/minecraftforge/fml/config/");
        if (scan.uses("net/minecraftforge/common/util/LazyOptional", "net/minecraftforge/common/capabilities/")) {
            c.add("capabilities");
        }
        if (scan.uses(FORGE_NETWORK) || scan.uses("slimeknights/mantle/network/")) {
            c.add("network");
        }
        if (client >= 10) {
            c.add("client:" + client);
        }
        if (!c.isEmpty()) {
            if (config) {
                c.add("config");
            }
            return new TierResult(Tier.C, c, "", Tier.C);
        }
        int classes = jar.classCountRaw();
        if (classes == 0 || (classes <= 2 && scan.count("tconstruct") == 0 && scan.count("forge") <= 6)) {
            return new TierResult(Tier.A, List.of(classes == 0 ? "data/resources only" : classes + " trivial class(es)"), "", Tier.A);
        }
        List<String> b = new ArrayList<>();
        if (config) {
            b.add("config");
        }
        if (client > 0) {
            b.add("client:" + client);
        }
        return new TierResult(Tier.B, b, "", Tier.B);
    }

    /** Verdict plus every reason that applies (the first reason explains the verdict). */
    public record VerdictResult(Verdict verdict, List<String> reasons, Map<String, Integer> shimsNeeded) {
    }

    /**
     * @param missingMods required mod ids that the target does not provide (forge/minecraft excluded)
     * @param tinkersAddon whether the jar depends on Tinkers at all
     */
    public static VerdictResult verdict(boolean tinkersAddon, Verifier.Result v, List<String> missingMods,
                                        int untranslatableData, List<String> loaderLevelCode) {
        List<String> reasons = new ArrayList<>();
        Map<String, Integer> shims = new LinkedHashMap<>();
        if (!tinkersAddon) {
            reasons.add("not a Tinkers addon (no Tinkers or Mantle dependency, or the jar is Tinkers or Mantle itself); left to NeoForge");
        }
        int brokenA = 0, brokenC = 0, brokenS = 0, forge = 0, unplanned = 0;
        List<String> examples = new ArrayList<>();
        for (UnresolvedRef r : v.refs()) {
            if (!r.runtime()) {
                continue;
            }
            switch (r.category()) {
                case A_MINECRAFT -> {
                    brokenA++;
                    if (examples.size() < 3) {
                        examples.add(r.symbol());
                    }
                }
                case C_TINKERS -> {
                    brokenC++;
                    if (examples.size() < 3) {
                        examples.add(r.symbol());
                    }
                }
                case B_FORGE -> {
                    forge++;
                    String k = r.shim() == null ? "UNPLANNED" : r.shim().name();
                    shims.merge(k, 1, Integer::sum);
                    if (r.shim() == ForgeCoverage.Level.UNPLANNED) {
                        unplanned++;
                    }
                }
                case S_SELF -> brokenS++;
                default -> {
                }
            }
        }
        int fatalMixins = 0, otherModMixins = 0;
        for (MixinIssue m : v.mixins()) {
            if (m.severity() == MixinIssue.Severity.FATAL) {
                if (m.category() == RefCategory.D_FOREIGN) {
                    otherModMixins++;
                } else if (m.category() == RefCategory.B_FORGE && m.kind() != MixinIssue.Kind.TARGET_IN_FORGE) {
                    // selector only differs by Forge types: fixed by the same type remap the shims need
                    forge++;
                    shims.merge("MIXIN_TYPE_REMAP", 1, Integer::sum);
                } else {
                    fatalMixins++;
                }
            } else if (m.kind() == MixinIssue.Kind.TARGET_IN_OTHER_MOD) {
                otherModMixins++;
            }
        }
        boolean broken = brokenA > 0 || brokenC > 0 || fatalMixins > 0 || !loaderLevelCode.isEmpty();
        if (!loaderLevelCode.isEmpty()) {
            reasons.add("loader level or class transforming code, which a translated mod cannot run: " + String.join("; ", loaderLevelCode));
        }
        if (brokenA > 0 || brokenC > 0) {
            reasons.add("runtime references that do not exist on 1.21.1: " + brokenA + " Minecraft, " + brokenC
                    + " Tinkers/Mantle (e.g. " + String.join(", ", examples) + ")");
        }
        if (fatalMixins > 0) {
            reasons.add(fatalMixins + " mixin problem(s) that stop the mixins from applying");
        }
        if (!missingMods.isEmpty()) {
            reasons.add("needs other mod(s) not present for 1.21.1: " + String.join(", ", missingMods));
        }
        if (forge > 0) {
            reasons.add(forge + " Forge API reference(s) need the Forge emulation " + shims
                    + (unplanned > 0 ? ", " + unplanned + " not covered by any planned shim" : ""));
        }
        if (otherModMixins > 0) {
            reasons.add(otherModMixins + " mixin(s) target other mods that are not installed");
        }
        if (brokenS > 0) {
            reasons.add(brokenS + " reference(s) inside the addon's own hierarchy do not resolve");
        }
        if (untranslatableData > 0) {
            reasons.add(untranslatableData + " data file(s) could not be translated");
        }
        Verdict verdict;
        if (!tinkersAddon) {
            verdict = Verdict.NOT_AN_ADDON;
        } else if (broken) {
            verdict = Verdict.PROVEN_BROKEN;
        } else if (!missingMods.isEmpty()) {
            verdict = Verdict.NEEDS_OTHER_MOD;
        } else if (forge > 0) {
            verdict = Verdict.NEEDS_SHIMS;
        } else {
            verdict = Verdict.WORKS_AS_IS;
        }
        if (reasons.isEmpty()) {
            reasons.add("every reference resolves after remapping");
        }
        return new VerdictResult(verdict, reasons, shims);
    }
}
