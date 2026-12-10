// Compile only stub of the L2 Core 3 (1.21.1, xkmc, LGPL) entity capability holder; never packaged.
package dev.xkmc.l2core.capability.attachment;

public class GeneralCapabilityHolder<E extends net.neoforged.neoforge.attachment.IAttachmentHolder, T extends GeneralCapabilityTemplate<E, T>> extends AttachmentDef<T> {
    public final net.minecraft.resources.ResourceLocation id = null;

    public GeneralCapabilityHolder(net.minecraft.resources.ResourceLocation id, Class<T> holderClass, java.util.function.Supplier<T> sup,
                                   Class<E> entityClass, java.util.function.Predicate<E> pred) {
        super(holderClass, sup);
    }

    public T getOrCreate(E e) {
        throw new AbstractMethodError();
    }
}
