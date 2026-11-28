package neotinkers.legacy.forge.common.capabilities;

import neotinkers.legacy.forge.common.util.LazyOptional;
import neotinkers.legacy.forge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The providers addons attached to one entity, kept as a NeoForge data attachment so serializable providers are saved
 * and loaded with the entity, as Forge did. Created on first capability lookup, or when the entity loads with saved
 * provider data; creating it posts {@link AttachCapabilitiesEvent.Entities}.
 */
final class CapabilityStore {
    private final Map<ResourceLocation, ICapabilityProvider> providers;

    CapabilityStore(IAttachmentHolder holder) {
        this.providers = holder instanceof Entity entity
                ? NeoForge.EVENT_BUS.post(new AttachCapabilitiesEvent.Entities(entity)).getCapabilities()
                : Map.of();
    }

    <T> LazyOptional<T> get(Capability<T> cap, @Nullable Direction side) {
        for (ICapabilityProvider provider : providers.values()) {
            LazyOptional<T> value = provider.getCapability(cap, side);
            if (value.isPresent()) {
                return value;
            }
        }
        return LazyOptional.empty();
    }

    /** Saves the serializable providers by key. */
    static final class Serializer implements IAttachmentSerializer<CompoundTag, CapabilityStore> {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public CapabilityStore read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            CapabilityStore store = new CapabilityStore(holder);
            store.providers.forEach((key, provider) -> {
                Tag saved = tag.get(key.toString());
                if (saved != null && provider instanceof ICapabilitySerializable serializable) {
                    serializable.deserializeNBT(saved);
                }
            });
            return store;
        }

        @Override
        @Nullable
        public CompoundTag write(CapabilityStore store, HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            store.providers.forEach((key, provider) -> {
                if (provider instanceof ICapabilitySerializable<?> serializable) {
                    tag.put(key.toString(), serializable.serializeNBT());
                }
            });
            return tag.isEmpty() ? null : tag;
        }
    }
}
