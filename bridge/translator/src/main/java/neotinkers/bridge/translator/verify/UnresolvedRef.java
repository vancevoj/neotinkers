package neotinkers.bridge.translator.verify;

/**
 * One distinct reference from the remapped addon that would fail on 1.21.1.
 *
 * @param kind      what fails
 * @param category  A/B/C/D/S
 * @param refType   method, field, class, supertype, abstract (unimplemented abstract method), override
 * @param owner     the class the reference points at after attribution (first non-addon class in the hierarchy)
 * @param namespace survey namespace of {@code owner} (minecraft, forge, tconstruct, mantle, libs, jdk, other...)
 * @param runtime   true when at least one site is on a runtime (non datagen) path
 * @param sites     number of referencing sites
 * @param example   first referencing site, {@code class.method(desc)}
 * @param detail    extra context (now-existing descriptors, missing supertype, ...)
 * @param shim      for B refs: how the planned Forge emulation would serve it
 */
public record UnresolvedRef(Kind kind, RefCategory category, String refType, String owner, String name, String desc,
                            String namespace, boolean runtime, int sites, String example, String detail,
                            ForgeCoverage.Level shim) {

    public enum Kind {
        MISSING_CLASS, MISSING_MEMBER, SIGNATURE_CHANGED, INACCESSIBLE, INCOMPATIBLE, MISSING_SUPERTYPE,
        UNIMPLEMENTED_ABSTRACT, LOST_OVERRIDE
    }

    /** Member references (methods and fields), the unit the survey counted. */
    public boolean isMember() {
        return refType.equals("method") || refType.equals("field");
    }

    public String symbol() {
        if (name == null) {
            return owner;
        }
        return owner + "." + name + (refType.equals("field") ? ":" + desc : desc);
    }
}
