package neotinkers.bridge.translator.mapping;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flat Forge 1.20.1 SRG member id ({@code m_41720_}, {@code f_41583_}) to Mojang name table.
 * SRG ids are globally unique (overrides share one id), so lookups need no owner or descriptor.
 * Class names need no mapping: Forge 1.20.1 production already uses Mojang class names.
 */
public final class SrgTable {
    /** An SRG member id on its own. */
    public static final Pattern SRG_ID = Pattern.compile("[mf]_\\d+_");
    /** An SRG member id inside a larger string, bounded by non identifier characters. */
    private static final Pattern SRG_TOKEN = Pattern.compile("(?<![A-Za-z0-9_$])([mf]_\\d+_)(?![A-Za-z0-9_$])");

    private final Map<String, String> table;
    private final Stats stats;

    public SrgTable(Map<String, String> table, Stats stats) {
        this.table = Map.copyOf(table);
        this.stats = stats;
    }

    /** Join statistics, the same numbers srgjoin.py prints. */
    public record Stats(int classes, int memberIds, int withoutMojangName, int ambiguous, List<String> ambiguousSample, String source) {
        public Stats {
            ambiguousSample = List.copyOf(ambiguousSample);
        }

        public Stats withSource(String s) {
            return new Stats(classes, memberIds, withoutMojangName, ambiguous, ambiguousSample, s);
        }
    }

    /** A table that maps nothing, for data-only work where no class file is ever remapped. */
    public static SrgTable empty() {
        return new SrgTable(Map.of(), new Stats(0, 0, 0, 0, List.of(), "empty"));
    }

    public static boolean isSrgId(String name) {
        return name != null && SRG_ID.matcher(name).matches();
    }

    /** Mojang name for an SRG id, or null when unknown (or not an SRG id). */
    public String get(String srg) {
        return table.get(srg);
    }

    /** Mojang name for an SRG id, or the input unchanged. */
    public String mapOrSelf(String name) {
        if (name == null || name.length() < 4 || name.charAt(1) != '_') {
            return name;
        }
        String m = table.get(name);
        return m == null ? name : m;
    }

    /** Replaces every known SRG token inside a string (refmap values, AT lines, reflection strings). */
    public String replaceTokens(String s) {
        if (s == null || s.indexOf('_') < 0) {
            return s;
        }
        Matcher m = SRG_TOKEN.matcher(s);
        StringBuilder sb = null;
        int last = 0;
        while (m.find()) {
            String mapped = table.get(m.group(1));
            if (mapped == null) {
                continue;
            }
            if (sb == null) {
                sb = new StringBuilder(s.length());
            }
            sb.append(s, last, m.start(1)).append(mapped);
            last = m.end(1);
        }
        if (sb == null) {
            return s;
        }
        return sb.append(s, last, s.length()).toString();
    }

    public int size() {
        return table.size();
    }

    public Map<String, String> asMap() {
        return Collections.unmodifiableMap(table);
    }

    public Stats stats() {
        return stats;
    }
}
