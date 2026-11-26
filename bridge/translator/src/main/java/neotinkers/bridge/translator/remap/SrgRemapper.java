package neotinkers.bridge.translator.remap;

import neotinkers.bridge.translator.mapping.SrgTable;
import org.objectweb.asm.commons.Remapper;

/**
 * ASM remapper from Forge 1.20.1 SRG member names to Mojang names. Owner agnostic because SRG ids are globally
 * unique. Class names are left alone (1.20.1 production class names are already Mojang names).
 * Also rewrites SRG tokens inside string constants (LDC and annotation values), which covers reflection through
 * {@code ObfuscationReflectionHelper}, {@code Class#getDeclaredField} and mixin selectors written with SRG names.
 * Not thread safe (it counts); create one per translation.
 */
public final class SrgRemapper extends Remapper {
    private final SrgTable table;
    private int memberRenames;
    private int stringRenames;

    public SrgRemapper(SrgTable table) {
        this.table = table;
    }

    @Override
    public String mapMethodName(String owner, String name, String descriptor) {
        return count(name, table.mapOrSelf(name));
    }

    @Override
    public String mapFieldName(String owner, String name, String descriptor) {
        return count(name, table.mapOrSelf(name));
    }

    @Override
    public String mapInvokeDynamicMethodName(String name, String descriptor) {
        // functional interfaces declared by Minecraft have SRG method names (e.g. BlockEntitySupplier.create)
        return count(name, table.mapOrSelf(name));
    }

    @Override
    public String mapRecordComponentName(String owner, String name, String descriptor) {
        return count(name, table.mapOrSelf(name));
    }

    @Override
    public Object mapValue(Object value) {
        if (value instanceof String s) {
            String r = table.replaceTokens(s);
            if (!r.equals(s)) {
                stringRenames++;
            }
            return r;
        }
        return super.mapValue(value);
    }

    private String count(String from, String to) {
        if (!from.equals(to)) {
            memberRenames++;
        }
        return to;
    }

    public int memberRenames() {
        return memberRenames;
    }

    public int stringRenames() {
        return stringRenames;
    }

    public SrgTable table() {
        return table;
    }
}
