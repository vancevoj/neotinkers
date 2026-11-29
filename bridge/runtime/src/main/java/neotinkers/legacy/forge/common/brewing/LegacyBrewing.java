package neotinkers.legacy.forge.common.brewing;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.brewing.BrewingRecipe;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Forge's static {@code BrewingRecipeRegistry.addRecipe}: NeoForge builds the brewing recipes anew for every world
 * from {@link RegisterBrewingRecipesEvent}, so recipes added the 1.20.1 way are kept here and handed to each build.
 */
public final class LegacyBrewing {
    private static final List<IBrewingRecipe> RECIPES = new CopyOnWriteArrayList<>();
    private static volatile boolean listening;

    private LegacyBrewing() {
    }

    /** Forge returned whether the recipe was added, which was always true. */
    public static boolean addRecipe(IBrewingRecipe recipe) {
        listen();
        return RECIPES.add(recipe);
    }

    public static boolean addRecipe(Ingredient input, Ingredient ingredient, ItemStack output) {
        return addRecipe(new BrewingRecipe(input, ingredient, output));
    }

    private static synchronized void listen() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(RegisterBrewingRecipesEvent.class, e -> {
                for (IBrewingRecipe r : RECIPES) {
                    e.getBuilder().addRecipe(r);
                }
            });
        }
    }
}
