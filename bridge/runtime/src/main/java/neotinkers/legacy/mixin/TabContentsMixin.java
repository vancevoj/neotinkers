package neotinkers.legacy.mixin;

import neotinkers.legacy.forge.event.LegacyTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 1.20.1's creative tab event kept one entry when the same stack was added twice; NeoForge's throws and the whole
 * tab fails. For items of translated 1.20.1 addons (also when added through a library such as Registrate) the duplicate is
 * skipped as on Forge; native mods keep NeoForge's check.
 */
@Mixin(value = BuildCreativeModeTabContentsEvent.class, remap = false)
public abstract class TabContentsMixin {
    @Inject(method = "assertNewEntryDoesNotAlreadyExists", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$keepFirst(InsertableLinkedOpenCustomHashSet<ItemStack> set, ItemStack entry, CallbackInfo ci) {
        if (set.contains(entry) && LegacyTabs.isLegacyItem(entry)) {
            ci.cancel();
        }
    }
}
