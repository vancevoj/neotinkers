package neotinkers.legacy.compat;

import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Create (and its catnip library) members whose shape changed between Create 6 on 1.20.1 and on 1.21.1. Reached by
 * reflection, so this class needs nothing from Create.
 */
public final class Create {
    private Create() {
    }

    /** {@code ProcessingRecipe.rollResults()}: 1.21.1 takes the random source */
    @SuppressWarnings("unchecked")
    public static List<ItemStack> rollResults(Object recipe) {
        try {
            Method m = recipe.getClass().getMethod("rollResults", RandomSource.class);
            return (List<ItemStack>) m.invoke(recipe, RandomSource.create());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create recipe has no rollResults(RandomSource)", e);
        }
    }

    /**
     * {@code AllRecipeTypes.find(Container, Level)}: 1.21.1 looks up with a recipe input and answers with a recipe holder;
     * 1.20.1 code gets the recipe. Forge's RecipeWrapper is NeoForge's (a recipe input) after translation.
     */
    public static java.util.Optional<?> find(Object type, Object container, Level level) {
        net.minecraft.world.item.crafting.RecipeInput input = container instanceof net.minecraft.world.item.crafting.RecipeInput ri ? ri
                : neotinkers.legacy.mc.LegacyRecipes.input((net.minecraft.world.Container) container);
        try {
            Method m = type.getClass().getMethod("find", net.minecraft.world.item.crafting.RecipeInput.class, Level.class);
            java.util.Optional<?> found = (java.util.Optional<?>) m.invoke(type, input, level);
            return found.map(h -> h instanceof net.minecraft.world.item.crafting.RecipeHolder<?> holder ? holder.value() : h);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create recipe type has no find(RecipeInput, Level)", e);
        }
    }

    /** catnip {@code PlacementOffset.placeInWorld}: 1.21.1 answers with an item interaction result */
    public static InteractionResult placeInWorld(Object offset, Level level, BlockItem item, Player player, InteractionHand hand, BlockHitResult hit) {
        try {
            Method m = offset.getClass().getMethod("placeInWorld", Level.class, BlockItem.class, Player.class, InteractionHand.class, BlockHitResult.class);
            Object result = m.invoke(offset, level, item, player, hand, hit);
            return result instanceof ItemInteractionResult r ? r.result() : (InteractionResult) result;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("catnip PlacementOffset has no placeInWorld", e);
        }
    }
}
