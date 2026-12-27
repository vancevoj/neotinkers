package slimeknights.tconstruct.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/**
 * Item tags can hold minecraft:air when a mod adds a block without an item to an item tag (Stone Zone copies the tags of
 * scorched stone onto all its variants, including Create's belt funnel, which has no item). On 1.21.1 an ingredient with an
 * empty stack can't be sent to clients, so every recipe using that tag broke joining a world with "Empty ItemStack not
 * allowed", and the empty stack would also match empty slots. Tag ingredients now leave those entries out (#54).
 */
@Mixin(Ingredient.TagValue.class)
public abstract class IngredientTagValueMixin {
  @Inject(method = "getItems", at = @At("RETURN"))
  private void tconstruct$skipEmptyStacks(CallbackInfoReturnable<Collection<ItemStack>> callback) {
    Collection<ItemStack> items = callback.getReturnValue();
    if (items.removeIf(ItemStack::isEmpty) && items.isEmpty()) {
      // same placeholder NeoForge shows for an empty tag
      ItemStack barrier = new ItemStack(Blocks.BARRIER);
      barrier.set(DataComponents.CUSTOM_NAME, Component.literal("Empty Tag: " + ((Ingredient.TagValue) (Object) this).tag().location()));
      items.add(barrier);
    }
  }
}
