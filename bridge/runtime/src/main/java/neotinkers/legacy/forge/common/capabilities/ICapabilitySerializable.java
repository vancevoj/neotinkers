package neotinkers.legacy.forge.common.capabilities;

import net.minecraft.nbt.Tag;

/** Forge's {@code ICapabilitySerializable}: a provider whose state is saved with its owner. */
public interface ICapabilitySerializable<T extends Tag> extends ICapabilityProvider {
    T serializeNBT();

    void deserializeNBT(T nbt);
}
