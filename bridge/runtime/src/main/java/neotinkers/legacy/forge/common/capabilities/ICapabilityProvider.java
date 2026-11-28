package neotinkers.legacy.forge.common.capabilities;

import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/** Forge's {@code ICapabilityProvider}: something that may have a value for a capability, optionally per side. */
public interface ICapabilityProvider {
    <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side);

    default <T> LazyOptional<T> getCapability(Capability<T> cap) {
        return getCapability(cap, null);
    }
}
