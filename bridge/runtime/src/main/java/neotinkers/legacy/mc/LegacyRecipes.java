package neotinkers.legacy.mc;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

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

    public static JsonElement toJson(Ingredient ingredient) {
        return Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow(JsonParseException::new);
    }

    public static Ingredient fromJson(JsonElement json) {
        return Ingredient.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new);
    }

    public static Ingredient fromJson(JsonElement json, boolean allowEmpty) {
        return (allowEmpty ? Ingredient.CODEC : Ingredient.CODEC_NONEMPTY).parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new);
    }

    /** Forge's RecipeWrapper took a modifiable handler (and was a Container); NeoForge's takes any handler */
    public static RecipeWrapper recipeWrapper(IItemHandlerModifiable handler) {
        return new RecipeWrapper(handler);
    }

    /* Same signatures as 1.20.1, but 1.21.1 hands out RecipeHolders: 1.20.1 code casts the elements to recipes */

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List getAllRecipesFor(RecipeManager manager, RecipeType type) {
        List<RecipeHolder<?>> holders = manager.getAllRecipesFor(type);
        List<Recipe<?>> out = new ArrayList<>(holders.size());
        for (RecipeHolder<?> holder : holders) {
            out.add(holder.value());
        }
        return out;
    }

    public static Collection<Recipe<?>> getRecipes(RecipeManager manager) {
        Collection<RecipeHolder<?>> holders = manager.getRecipes();
        List<Recipe<?>> out = new ArrayList<>(holders.size());
        for (RecipeHolder<?> holder : holders) {
            out.add(holder.value());
        }
        return out;
    }

    public static Optional<? extends Recipe<?>> byKey(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).map(RecipeHolder::value);
    }
}
