package neotinkers.legacy.forge.common.capabilities;

import neotinkers.legacy.forge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Forge's {@code Capability}: the key of one capability type. NeoForge 21 replaced capabilities with typed block,
 * entity and item capabilities; a legacy capability can name the NeoForge capabilities it corresponds to (the ones in
 * {@link ForgeCapabilities}) and can carry an entity resolver for data that lives elsewhere now (see
 * {@link #forEntity}). Capabilities of addons ({@link CapabilityManager#get}) only reach providers attached by
 * addons. Lookups go through {@link LegacyCapabilities}.
 */
public final class Capability<T> {
    private final String name;
    @Nullable
    final BlockCapability<T, Direction> block;
    @Nullable
    final EntityCapability<T, Direction> entitySided;
    @Nullable
    final EntityCapability<T, Void> entity;
    @Nullable
    final ItemCapability<T, Void> item;
    @Nullable
    final Function<Entity, T> entityResolver;

    Capability(String name, @Nullable BlockCapability<T, Direction> block, @Nullable EntityCapability<T, Direction> entitySided,
               @Nullable EntityCapability<T, Void> entity, @Nullable ItemCapability<T, Void> item, @Nullable Function<Entity, T> entityResolver) {
        this.name = name;
        this.block = block;
        this.entitySided = entitySided;
        this.entity = entity;
        this.item = item;
        this.entityResolver = entityResolver;
    }

    /** A capability of an addon: only providers attached by addons answer it. */
    static <T> Capability<T> of(String name) {
        return new Capability<>(name, null, null, null, null, null);
    }

    /**
     * A capability whose value on an entity comes from {@code resolver} (null result: not present), for Forge
     * capabilities whose data NeoForge mods now keep in attachments or fields.
     */
    public static <T> Capability<T> forEntity(String name, Function<Entity, T> resolver) {
        return new Capability<>(name, null, null, null, null, resolver);
    }

    /** A capability answered by a NeoForge item capability (a mod's own item capability that was a Forge capability on 1.20.1). */
    public static <T> Capability<T> forItem(String name, ItemCapability<T, Void> item) {
        return new Capability<>(name, null, null, null, item, null);
    }

    public String getName() {
        return name;
    }

    /** Always true: there is no registration step any more. */
    public boolean isRegistered() {
        return true;
    }

    /** {@code inst} when {@code toCheck} is this capability, else empty. */
    public <R> LazyOptional<R> orEmpty(Capability<R> toCheck, LazyOptional<T> inst) {
        return this == toCheck ? inst.cast() : LazyOptional.empty();
    }

    @Override
    public String toString() {
        return "Capability[" + name + "]";
    }
}
