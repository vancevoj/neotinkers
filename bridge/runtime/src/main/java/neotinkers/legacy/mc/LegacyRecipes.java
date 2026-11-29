package neotinkers.legacy.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/** In 1.21.1 a recipe no longer knows its id; the RecipeHolder that wraps it does. */
public final class LegacyRecipes {
    private static final Map<Recipe<?>, ResourceLocation> IDS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static RecipeManager indexed;

    private LegacyRecipes() {
    }

    /** The id of a loaded recipe, found through the recipe manager of the current side. */
    public static ResourceLocation getId(Recipe<?> recipe) {
        RecipeManager manager = manager();
        if (manager != null && manager != indexed) {
            synchronized (IDS) {
                IDS.clear();
                for (RecipeHolder<?> holder : manager.getRecipes()) {
                    IDS.put(holder.value(), holder.id());
                }
                indexed = manager;
            }
        }
        ResourceLocation id = IDS.get(recipe);
        return id != null ? id : ResourceLocation.fromNamespaceAndPath("neotinkers_legacy", "unknown_recipe");
    }

    /**
     * Lookup with a legacy container: Tinkers and Mantle containers are RecipeInputs in Neo Tinkers' already; for vanilla
     * types a one slot container becomes a single item input. Returns the recipe itself, as 1.20.1 did.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Optional getRecipeFor(RecipeManager manager, RecipeType type, Container container, Level level) {
        RecipeInput input;
        if (container instanceof RecipeInput ri) {
            input = ri;
        } else if (container.getContainerSize() >= 1) {
            input = new SingleRecipeInput(container.getItem(0));
        } else {
            return Optional.empty();
        }
        return manager.getRecipeFor(type, input, level).map(h -> ((RecipeHolder) h).value());
    }

    private static RecipeManager manager() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            return server.getRecipeManager();
        }
        if (FMLEnvironment.dist.isClient()) {
            RecipeManager client = Client.manager();
            if (client != null) {
                return client;
            }
        }
        return server == null ? null : server.getRecipeManager();
    }

    private static final class Client {
        static RecipeManager manager() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level == null ? null : mc.level.getRecipeManager();
        }
    }
}
