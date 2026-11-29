package neotinkers.bridge.check;

import neotinkers.bridge.translator.AddonReport;
import neotinkers.bridge.translator.AddonReport.CategoryCount;
import neotinkers.bridge.translator.data.DataTranslator;
import neotinkers.bridge.translator.mapping.SrgTable;
import neotinkers.bridge.translator.meta.TargetVersions;
import neotinkers.bridge.translator.verify.AtIssue;
import neotinkers.bridge.translator.verify.MixinIssue;
import neotinkers.bridge.translator.verify.TargetClasspath;
import neotinkers.bridge.translator.verify.UnresolvedRef;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Plain text rendering of the reports. */
final class TextReport {
    private TextReport() {
    }

    static void header(StringBuilder sb, SrgTable table, List<String> events, TargetClasspath target, TargetVersions v, int jars) {
        SrgTable.Stats s = table.stats();
        sb.append("Neo Tinkers' Addon Bridge: compatibility check (P1)\n");
        sb.append("mappings: SRG 1.20.1 -> Mojang, ").append(table.size()).append(" names (member ids ").append(s.memberIds())
                .append(", without Mojang name ").append(s.withoutMojangName()).append(", ambiguous ").append(s.ambiguous())
                .append(", from ").append(s.source()).append(")\n");
        for (String e : events) {
            sb.append("  ").append(e).append('\n');
        }
        sb.append("target: ").append(target.entries().size()).append(" classpath entries; Neo Tinkers' ").append(v.tconstruct())
                .append(", Neo Mantle ").append(v.mantle()).append(", Minecraft ").append(v.minecraft()).append('\n');
        for (TargetClasspath.Entry e : target.entries()) {
            if (e.role() != TargetClasspath.Role.LIBRARY) {
                sb.append("  ").append(e.role()).append(": ").append(e.source().label()).append('\n');
            }
        }
        sb.append("addon jars: ").append(jars).append("\n\n");
        sb.append("Categories: A Minecraft 1.20.1->1.21.1, B Forge->NeoForge, C Tinkers/Mantle, D other mod, S addon internal.\n");
        sb.append("Counts are distinct references on runtime paths (datagen-only code excluded): members/classes/structural.\n\n");
    }

    static void addon(StringBuilder sb, AddonReport r, int maxRefs) {
        sb.append("== ").append(r.file()).append('\n');
        sb.append("   mods: ").append(r.modIds().isEmpty() ? "(none)" : String.join(", ", r.modIds()))
                .append("   tinkers dependency: ").append(r.tinkersDependency());
        if (r.tconstructRange() != null) {
            sb.append(" ").append(r.tconstructRange());
        }
        sb.append('\n');
        if (r.modsTomlError() != null) {
            sb.append("   mods.toml error: ").append(r.modsTomlError()).append('\n');
        }
        sb.append("   VERDICT: ").append(r.verdict()).append("   tier: ").append(r.tier());
        if (!r.dKind().isEmpty()) {
            sb.append(" (").append(r.dKind()).append(")");
        }
        if (!r.tierReasons().isEmpty()) {
            sb.append("  [").append(String.join("; ", r.tierReasons())).append(']');
        }
        sb.append('\n');
        for (String reason : r.verdictReasons()) {
            sb.append("     - ").append(reason).append('\n');
        }
        if (!r.requiredMods().isEmpty()) {
            sb.append("   requires: ").append(String.join(", ", r.requiredMods()));
            if (!r.missingMods().isEmpty()) {
                sb.append("   (missing: ").append(String.join(", ", r.missingMods())).append(')');
            }
            sb.append('\n');
        }
        AddonReport.Stats st = r.stats();
        sb.append("   classes ").append(st.classes()).append(", datagen classes ").append(st.datagenClasses())
                .append(", mixin classes ").append(st.mixinClasses()).append(", AT entries ").append(st.atEntries())
                .append(", SRG renames ").append(st.memberRenames()).append(" (+").append(st.stringRenames()).append(" in strings, ")
                .append(st.refmapRenames()).append(" in refmaps, ").append(st.atRenames()).append(" in AT)\n");
        sb.append("   runtime  ").append(counts(r.counts().runtime())).append('\n');
        sb.append("   datagen  ").append(counts(r.counts().datagenOnly())).append('\n');
        if (!r.shimsNeeded().isEmpty()) {
            sb.append("   Forge emulation needed (runtime): ").append(r.shimsNeeded()).append('\n');
        }
        int shown = 0;
        for (UnresolvedRef u : r.unresolved()) {
            if (!u.runtime() || shown >= maxRefs) {
                continue;
            }
            if (shown == 0) {
                sb.append("   first unresolved runtime references:\n");
            }
            shown++;
            sb.append("     ").append(u.category().letter()).append(' ').append(pad(u.kind().name(), 22)).append(' ')
                    .append(u.refType()).append(' ').append(u.symbol());
            if (u.shim() != null) {
                sb.append("  [").append(u.shim()).append(']');
            }
            if (u.detail() != null) {
                sb.append("  (").append(u.detail()).append(')');
            }
            sb.append("  x").append(u.sites()).append(" e.g. ").append(u.example()).append('\n');
        }
        long rtTotal = r.unresolved().stream().filter(UnresolvedRef::runtime).count();
        if (rtTotal > shown) {
            sb.append("     ... ").append(rtTotal - shown).append(" more (see JSON)\n");
        }
        if (!r.mixinIssues().isEmpty()) {
            sb.append("   mixin issues: ").append(r.counts().mixinFatal()).append(" fatal, ").append(r.counts().mixinSilent()).append(" silent\n");
            int n = 0;
            for (MixinIssue m : r.mixinIssues()) {
                if (n++ >= maxRefs) {
                    sb.append("     ... ").append(r.mixinIssues().size() - maxRefs).append(" more\n");
                    break;
                }
                sb.append("     ").append(m.severity()).append(' ').append(m.category().letter()).append(' ').append(m.kind())
                        .append(' ').append(m.mixin() == null ? m.config() : m.mixin());
                if (m.target() != null) {
                    sb.append(" -> ").append(m.target());
                }
                if (m.injector() != null) {
                    sb.append(" @").append(m.injector());
                }
                if (m.selector() != null) {
                    sb.append(' ').append(m.selector());
                }
                if (m.detail() != null) {
                    sb.append("  (").append(m.detail()).append(')');
                }
                sb.append('\n');
            }
        }
        if (!r.atIssues().isEmpty()) {
            sb.append("   access transformer targets missing: ").append(r.atIssues().size()).append('\n');
            int n = 0;
            for (AtIssue a : r.atIssues()) {
                if (n++ >= Math.min(maxRefs, 6)) {
                    sb.append("     ... ").append(r.atIssues().size() - Math.min(maxRefs, 6)).append(" more\n");
                    break;
                }
                sb.append("     ").append(a.category().letter()).append(' ').append(a.kind()).append(" line ").append(a.line()).append(": ")
                        .append(a.entry());
                if (a.detail() != null) {
                    sb.append("  (").append(a.detail()).append(')');
                }
                sb.append('\n');
            }
        }
        DataTranslator.Stats ds = r.data().stats();
        if (ds.dataFiles() + ds.assetFiles() > 0) {
            sb.append("   data: ").append(ds.dataFiles()).append(" data + ").append(ds.assetFiles()).append(" asset files, ")
                    .append(ds.pathRenamed()).append(" moved, ").append(ds.jsonRewritten()).append(" rewritten, ")
                    .append(ds.forgeTagRefs()).append(" forge tag refs mapped, ").append(ds.untranslatableFiles()).append(" untranslatable, ")
                    .append(r.data().warnings()).append(" warnings\n");
            int n = 0;
            for (DataTranslator.Issue i : r.data().untranslatable()) {
                if (n++ >= Math.min(maxRefs, 8)) {
                    sb.append("     ... ").append(r.data().untranslatable().size() - Math.min(maxRefs, 8)).append(" more untranslatable\n");
                    break;
                }
                sb.append("     untranslatable ").append(i.path()).append(": ").append(i.message()).append('\n');
            }
        }
        for (AddonReport.NestedJarInfo nj : r.jarJar()) {
            sb.append("   jar-in-jar: ").append(nj.path()).append(nj.identifier() == null ? "" : " (" + nj.identifier() + ")")
                    .append(nj.forgeMod() ? " is a Forge mod " + nj.modIds() + ", needs translation too" : "").append('\n');
        }
        for (String note : r.metadataNotes()) {
            sb.append("   metadata: ").append(note).append('\n');
        }
        for (String e : r.errors()) {
            sb.append("   error: ").append(e).append('\n');
        }
        sb.append('\n');
    }

    static void summary(StringBuilder sb, List<AddonReport> reports, List<String[]> failures) {
        Map<String, Integer> verdicts = new TreeMap<>();
        Map<String, Integer> tiers = new TreeMap<>();
        sb.append("== Summary\n");
        sb.append(String.format("%-48s %-16s %-4s %6s %6s %6s %6s %6s %6s%n", "jar", "verdict", "tier", "rtA", "rtB", "rtC", "rtD", "mixF", "dataX"));
        for (AddonReport r : reports) {
            verdicts.merge(r.verdict().name(), 1, Integer::sum);
            if (r.tinkersDependency().isAddon()) {
                tiers.merge(r.tier().name(), 1, Integer::sum);
            }
            Map<String, CategoryCount> rt = r.counts().runtime();
            sb.append(String.format("%-48s %-16s %-4s %6d %6d %6d %6d %6d %6d%n", trim(r.file(), 48), r.verdict(), r.tier(),
                    rt.get("A").total(), rt.get("B").total(), rt.get("C").total(), rt.get("D").total(), r.counts().mixinFatal(),
                    r.data().stats().untranslatableFiles()));
        }
        for (String[] f : failures) {
            sb.append(String.format("%-48s FAILED: %s%n", trim(f[0], 48), f[1]));
        }
        sb.append("verdicts: ").append(verdicts).append('\n');
        sb.append("tiers (Tinkers addons only): ").append(tiers).append('\n');
    }

    private static String counts(Map<String, CategoryCount> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, CategoryCount> e : m.entrySet()) {
            CategoryCount c = e.getValue();
            sb.append(e.getKey()).append(' ').append(c.members()).append('/').append(c.classes()).append('/').append(c.structural()).append("  ");
        }
        return sb.toString().trim();
    }

    private static String pad(String s, int n) {
        return s.length() >= n ? s : s + " ".repeat(n - s.length());
    }

    private static String trim(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 2) + "..";
    }
}
