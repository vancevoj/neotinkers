package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.jar.AccessTransformer;

import java.util.ArrayList;
import java.util.List;

/** Checks that every (remapped) access transformer target exists on 1.21.1. */
final class AtChecker {
    private AtChecker() {
    }

    static List<AtIssue> check(AccessTransformer at, ClassLookup lookup) {
        List<AtIssue> out = new ArrayList<>();
        if (at == null) {
            return out;
        }
        for (String raw : at.unparsed()) {
            out.add(new AtIssue(0, raw.trim(), AtIssue.Kind.UNPARSED, RefCategory.S_SELF, null));
        }
        for (AccessTransformer.Entry e : at.entries()) {
            ClassInfo c = lookup.find(e.className());
            RefCategory cat = RefCategory.of(e.className());
            String shown = e.raw().replaceAll("#.*", "").trim();
            if (c == null) {
                out.add(new AtIssue(e.line(), shown, AtIssue.Kind.CLASS_MISSING, cat, null));
                continue;
            }
            if (e.isClass() || e.isWildcard()) {
                continue;
            }
            if (e.isMethod()) {
                if (c.method(e.member(), e.desc()) == null) {
                    List<String> now = new ArrayList<>();
                    for (ClassInfo.MemberInfo m : c.methods()) {
                        if (m.name().equals(e.member())) {
                            now.add(m.desc());
                        }
                    }
                    out.add(new AtIssue(e.line(), shown, AtIssue.Kind.MEMBER_MISSING, cat,
                            now.isEmpty() ? "no method named " + e.member() : "now " + String.join(" | ", now)));
                }
            } else {
                boolean found = false;
                for (ClassInfo.MemberInfo f : c.fields()) {
                    if (f.name().equals(e.member())) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    out.add(new AtIssue(e.line(), shown, AtIssue.Kind.MEMBER_MISSING, cat, "no field named " + e.member()));
                }
            }
        }
        return out;
    }
}
