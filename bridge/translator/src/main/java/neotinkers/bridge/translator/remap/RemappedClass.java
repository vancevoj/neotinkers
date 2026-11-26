package neotinkers.bridge.translator.remap;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

import java.util.Set;

/**
 * A class after SRG to Mojang remapping.
 *
 * @param node         remapped tree (do not mutate when shared)
 * @param srgMethods   {@code name + desc} (after remap) of methods that had SRG names, i.e. overrides of
 *                     Minecraft methods in 1.20.1; used to detect overrides that no longer override anything
 * @param originalBytes the untouched class file, for survey style constant pool statistics
 */
public record RemappedClass(String name, ClassNode node, Set<String> srgMethods, byte[] originalBytes) {

    /** Serialises the remapped class (frames are copied, not recomputed, so no class loading is needed). */
    public byte[] toBytes() {
        ClassWriter cw = new ClassWriter(0);
        node.accept(cw);
        return cw.toByteArray();
    }
}
