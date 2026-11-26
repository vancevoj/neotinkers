package neotinkers.bridge.translator.jar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An access transformer file ({@code META-INF/accesstransformer.cfg}). The format is the same on Forge 1.20.1
 * and NeoForge 1.21.1: {@code <access>[-f|+f] <dotted.Class> [field | method(desc) | * | *()]}.
 */
public final class AccessTransformer {
    /** One AT line. {@code member} is null for class entries; {@code desc} is non-null for methods. */
    public record Entry(int line, String access, String className, String member, String desc, String raw) {
        public boolean isClass() {
            return member == null;
        }

        public boolean isMethod() {
            return desc != null;
        }

        public boolean isWildcard() {
            return "*".equals(member);
        }

        /** Access level only, without the final modifier suffix. */
        public String level() {
            return access.replace("-f", "").replace("+f", "");
        }
    }

    private final List<String> lines;
    private final List<Entry> entries = new ArrayList<>();
    private final List<String> unparsed = new ArrayList<>();

    public AccessTransformer(String text) {
        this.lines = List.of(text.split("\r?\n", -1));
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            int hash = l.indexOf('#');
            String s = (hash >= 0 ? l.substring(0, hash) : l).trim();
            if (s.isEmpty()) {
                continue;
            }
            String[] t = s.split("\\s+");
            if (t.length < 2) {
                unparsed.add(l);
                continue;
            }
            String cls = t[1].replace('.', '/');
            String member = null;
            String desc = null;
            if (t.length >= 3) {
                String m = t[2];
                int p = m.indexOf('(');
                if (p >= 0) {
                    member = m.substring(0, p);
                    desc = m.substring(p);
                } else {
                    member = m;
                }
            }
            entries.add(new Entry(i + 1, t[0], cls, member, desc, l));
        }
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public List<String> lines() {
        return lines;
    }

    public List<String> unparsed() {
        return Collections.unmodifiableList(unparsed);
    }

    /** Non-empty, non-comment lines (parsed or not), the survey's AT entry count. */
    public int size() {
        return entries.size() + unparsed.size();
    }
}
