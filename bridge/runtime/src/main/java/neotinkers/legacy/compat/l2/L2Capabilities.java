package neotinkers.legacy.compat.l2;

import dev.xkmc.l2core.capability.attachment.GeneralCapabilityHolder;
import dev.xkmc.l2core.capability.attachment.GeneralCapabilityTemplate;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import neotinkers.legacy.forge.common.capabilities.Capability;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * L2 Library 2 (1.20.1) entity capabilities ({@code GeneralCapabilityHolder} over a Forge capability) are L2 Core 3 holders
 * over a NeoForge data attachment: the holder an addon makes is an L2 Core 3 holder, and its attachment type is registered
 * under the holder's id, which L2 mods do through their own registers.
 */
public final class L2Capabilities {
    private static final List<GeneralCapabilityHolder<?, ?>> HOLDERS = new CopyOnWriteArrayList<>();

    private L2Capabilities() {
    }

    /** Registers the attachment types of the holders addons made while they were constructed */
    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, L2Capabilities::register);
    }

    private static void register(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, helper -> {
            for (GeneralCapabilityHolder<?, ?> holder : HOLDERS) {
                helper.register(holder.id, holder.type());
            }
        });
    }

    /**
     * {@code new GeneralCapabilityHolder(id, capability, holderClass, supplier, entityClass, predicate)} of L2 Library 2: the
     * Forge capability is not needed any more.
     */
    public static <E extends IAttachmentHolder, T extends GeneralCapabilityTemplate<E, T>> GeneralCapabilityHolder<E, T> holder(
            ResourceLocation id, Capability<T> capability, Class<T> holderClass, Supplier<T> supplier, Class<E> entityClass, Predicate<E> predicate) {
        GeneralCapabilityHolder<E, T> holder = new GeneralCapabilityHolder<>(id, holderClass, supplier, entityClass, predicate);
        HOLDERS.add(holder);
        return holder;
    }
}
