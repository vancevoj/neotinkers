package neotinkers.bridge.translator.verify;

/** An access transformer line whose target does not exist on 1.21.1 (after remapping). */
public record AtIssue(int line, String entry, Kind kind, RefCategory category, String detail) {
    public enum Kind { CLASS_MISSING, MEMBER_MISSING, UNPARSED }
}
