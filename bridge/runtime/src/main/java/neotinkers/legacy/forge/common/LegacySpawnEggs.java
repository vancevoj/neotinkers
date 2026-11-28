package neotinkers.legacy.forge.common;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import org.jetbrains.annotations.Nullable;

/** {@code ForgeSpawnEggItem.fromEntityType}: the modded (deferred) egg of a type, else the vanilla one. */
public final class LegacySpawnEggs {
    private LegacySpawnEggs() {
    }

    @Nullable
    public static SpawnEggItem fromEntityType(@Nullable EntityType<?> type) {
        SpawnEggItem egg = DeferredSpawnEggItem.deferredOnlyById(type);
        return egg != null ? egg : SpawnEggItem.byId(type);
    }
}
