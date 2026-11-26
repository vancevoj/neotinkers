package neotinkers.bridge.translator.mapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Joins MCPConfig {@code joined.tsrg} (obf to SRG) with Mojang ProGuard mappings (Mojang to obf) into a flat
 * SRG id to Mojang name table. A port of {@code loader/tools/srgjoin.py}: methods are matched with the
 * exact obfuscated descriptor, fields by obfuscated name, client then server mappings with later lines winning.
 * One deliberate fix: ProGuard "obf" class names are normalised to slashes (see below).
 */
public final class SrgJoiner {
    private static final Map<String, String> PRIM = Map.of("void", "V", "boolean", "Z", "byte", "B", "char", "C",
            "short", "S", "int", "I", "long", "J", "float", "F", "double", "D");
    private static final Pattern METH = Pattern.compile("^\\s+(?:\\d+:\\d+:)?(\\S+) (\\S+)\\((.*)\\)(?::\\d+:\\d+)? -> (\\S+)$");
    private static final Pattern FIELD = Pattern.compile("^\\s+(\\S+) (\\S+) -> (\\S+)$");

    private SrgJoiner() {
    }

    /** One ProGuard method line, kept with Mojang type names until all classes are known. */
    private record PgMethod(String obfClass, String obf, String args, String ret, String name) {
    }

    /**
     * @param tsrg      joined.tsrg contents
     * @param proguards Mojang client.txt then server.txt
     */
    public static SrgTable join(Reader tsrg, List<Reader> proguards) throws IOException {
        Map<String, String> clsO2m = new LinkedHashMap<>();
        // obf class -> (obf field name -> mojang name)
        Map<String, Map<String, String>> fields = new HashMap<>();
        // keyed like srgjoin.py: (obfclass, obf, args, ret); later files overwrite
        Map<String, PgMethod> methods = new LinkedHashMap<>();
        for (Reader r : proguards) {
            BufferedReader br = new BufferedReader(r);
            String cur = null;
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("#")) {
                    continue;
                }
                if (!line.startsWith(" ")) {
                    String l = line.stripTrailing();
                    if (l.endsWith(":")) {
                        l = l.substring(0, l.length() - 1);
                    }
                    int arrow = l.indexOf(" -> ");
                    if (arrow < 0) {
                        continue;
                    }
                    String moj = l.substring(0, arrow);
                    // Classes Mojang leaves unobfuscated (MinecraftServer, com.mojang.blaze3d...) carry a dotted
                    // "obf" name here but a slashed one in the tsrg; srgjoin.py compared them raw and lost those
                    // members (345 ids). Normalising is a no-op for obfuscated names, which contain no dots.
                    String obf = l.substring(arrow + 4).replace('.', '/');
                    clsO2m.put(obf, moj);
                    cur = obf;
                    continue;
                }
                Matcher m = METH.matcher(line);
                if (m.matches()) {
                    String ret = m.group(1), name = m.group(2), args = m.group(3), obf = m.group(4);
                    methods.put(cur + '\0' + obf + '\0' + args + '\0' + ret, new PgMethod(cur, obf, args, ret, name));
                    continue;
                }
                Matcher f = FIELD.matcher(line);
                if (f.matches()) {
                    fields.computeIfAbsent(cur, k -> new HashMap<>()).put(f.group(3), f.group(2));
                }
            }
        }
        Map<String, String> m2o = new HashMap<>();
        for (Map.Entry<String, String> e : clsO2m.entrySet()) {
            m2o.put(e.getValue(), e.getKey());
        }
        // (obfclass, obfname, obfdesc) -> mojang name
        Map<String, String> mindex = new HashMap<>(methods.size() * 2);
        for (PgMethod pm : methods.values()) {
            StringBuilder d = new StringBuilder("(");
            if (!pm.args().isEmpty()) {
                for (String a : pm.args().split(",")) {
                    if (!a.isEmpty()) {
                        d.append(t2d(a, m2o));
                    }
                }
            }
            d.append(')').append(t2d(pm.ret(), m2o));
            mindex.put(pm.obfClass() + '\0' + pm.obf() + '\0' + d, pm.name());
        }

        Map<String, Set<String>> srg2moj = new LinkedHashMap<>();
        BufferedReader br = new BufferedReader(tsrg);
        String cur = null;
        int classes = 0;
        String line;
        while ((line = br.readLine()) != null) {
            if (line.startsWith("tsrg2")) {
                continue;
            }
            if (!line.startsWith("\t")) {
                String[] p = line.trim().split("\\s+");
                if (p.length > 0 && !p[0].isEmpty()) {
                    cur = p[0];
                    classes++;
                }
                continue;
            }
            if (line.startsWith("\t\t")) {
                continue;
            }
            String[] parts = line.trim().split("\\s+");
            String srg;
            String mj;
            if (parts.length == 3) {
                srg = parts[1];
                Map<String, String> fm = fields.get(cur);
                mj = fm == null ? null : fm.get(parts[0]);
            } else if (parts.length >= 4) {
                srg = parts[2];
                mj = mindex.get(cur + '\0' + parts[0] + '\0' + parts[1]);
            } else {
                continue;
            }
            if (!(srg.startsWith("m_") || srg.startsWith("f_"))) {
                continue;
            }
            Set<String> s = srg2moj.computeIfAbsent(srg, k -> new LinkedHashSet<>());
            if (mj != null) {
                for (String x : mj.split("\\|")) {
                    s.add(x);
                }
            } else {
                s.add(null);
            }
        }

        Map<String, String> table = new HashMap<>(srg2moj.size() * 2);
        int unmapped = 0;
        List<String> ambiguous = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : srg2moj.entrySet()) {
            Set<String> names = new TreeSet<>();
            for (String n : e.getValue()) {
                if (n != null) {
                    names.add(n);
                }
            }
            if (names.isEmpty()) {
                unmapped++;
                continue;
            }
            if (names.size() > 1) {
                ambiguous.add(e.getKey());
            }
            // deterministic choice for the (so far never seen) ambiguous case
            table.put(e.getKey(), names.iterator().next());
        }
        return new SrgTable(table, new SrgTable.Stats(classes, srg2moj.size(), unmapped, ambiguous.size(),
                ambiguous.subList(0, Math.min(8, ambiguous.size())), "joined"));
    }

    private static String t2d(String t, Map<String, String> m2o) {
        int dims = 0;
        String b = t;
        while (b.endsWith("[]")) {
            dims++;
            b = b.substring(0, b.length() - 2);
        }
        String d = PRIM.get(b);
        if (d == null) {
            d = "L" + m2o.getOrDefault(b, b).replace('.', '/') + ";";
        }
        return "[".repeat(dims) + d;
    }
}
