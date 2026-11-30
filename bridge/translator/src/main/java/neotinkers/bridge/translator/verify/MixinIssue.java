package neotinkers.bridge.translator.verify;

/**
 * A mixin problem found after remapping.
 *
 * @param severity FATAL: Mixin would refuse to apply (crash at class load); SILENT: the injection is skipped and the
 *                 feature quietly breaks (require = 0); INFO: noteworthy but harmless or not checkable
 */
public record MixinIssue(String config, String mixin, String target, String injector, String selector, Kind kind,
                         Severity severity, RefCategory category, String detail) {

    public enum Kind {
        CONFIG_MISSING, CONFIG_UNREADABLE, MIXIN_PLUGIN, MIXIN_CLASS_MISSING, TARGET_IN_FORGE, TARGET_MISSING,
        TARGET_IN_OTHER_MOD, TARGET_METHOD_MISSING, OVERWRITE_TARGET_MISSING, SHADOW_MISSING, ACCESSOR_TARGET_MISSING,
        AT_TARGET_UNRESOLVED, AT_TARGET_NOT_IN_METHOD, ENUM_CONSTRUCTOR_MISSING
    }

    public enum Severity { FATAL, SILENT, INFO }
}
