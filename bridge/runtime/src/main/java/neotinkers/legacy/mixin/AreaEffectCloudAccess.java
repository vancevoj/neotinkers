package neotinkers.legacy.mixin;

import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.item.alchemy.PotionContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The potion contents of an effect cloud, which 1.21.1 only sets: legacy calls change one part of them. */
@Mixin(value = AreaEffectCloud.class, remap = false)
public interface AreaEffectCloudAccess {
    @Accessor("potionContents")
    PotionContents getNeotinkersLegacyPotionContents();
}
