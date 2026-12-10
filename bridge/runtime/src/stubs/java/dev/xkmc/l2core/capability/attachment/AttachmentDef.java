// Compile only stub of the L2 Core 3 (1.21.1, xkmc, LGPL) attachment definition the bridge uses; never packaged.
package dev.xkmc.l2core.capability.attachment;

public class AttachmentDef<E> {
    public AttachmentDef(Class<E> cls, java.util.function.Supplier<E> sup) {
    }

    public net.neoforged.neoforge.attachment.AttachmentType<E> type() {
        throw new AbstractMethodError();
    }
}
