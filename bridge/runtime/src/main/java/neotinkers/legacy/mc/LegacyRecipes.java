package neotinkers.legacy.mc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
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

    /** A 1.20.1 container as the 1.21.1 recipe input the recipe expects */
    public static RecipeInput input(Container container) {
        if (container instanceof RecipeInput ri) {
            return ri;
        }
        if (container instanceof CraftingContainer crafting) {
            return crafting.asCraftInput();
        }
        return new SingleRecipeInput(container.getContainerSize() >= 1 ? container.getItem(0) : ItemStack.EMPTY);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean matches(Recipe recipe, Container container, Level level) {
        return recipe.matches(input(container), level);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ItemStack assemble(Recipe recipe, Container container, RegistryAccess access) {
        return recipe.assemble(input(container), access);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List getRecipesFor(RecipeManager manager, RecipeType type, Container container, Level level) {
        List<RecipeHolder<?>> holders = manager.getRecipesFor(type, input(container), level);
        List<Recipe<?>> out = new ArrayList<>(holders.size());
        for (RecipeHolder<?> holder : holders) {
            out.add(holder.value());
        }
        return out;
    }

    /** 1.20.1 network form of an ingredient: the buffer is a registry buffer in game */
    public static Ingredient fromNetwork(FriendlyByteBuf buf) {
        return Ingredient.CONTENTS_STREAM_CODEC.decode(registryBuf(buf));
    }

    public static void toNetwork(Ingredient ingredient, FriendlyByteBuf buf) {
        Ingredient.CONTENTS_STREAM_CODEC.encode(registryBuf(buf), ingredient);
    }

    public static RegistryFriendlyByteBuf registryBuf(FriendlyByteBuf buf) {
        if (buf instanceof RegistryFriendlyByteBuf r) {
            return r;
        }
        return new RegistryFriendlyByteBuf(buf, LegacyContext.live());
    }

    /** 1.20.1 {@code ShapedRecipe.itemStackFromJson}: {item, count, nbt} */
    public static ItemStack itemStackFromJson(JsonObject json) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(GsonHelper.getAsString(json, "item")));
        ItemStack stack = new ItemStack(item, GsonHelper.getAsInt(json, "count", 1));
        if (json.has("nbt")) {
            try {
                JsonElement nbt = json.get("nbt");
                CompoundTag tag = nbt.isJsonObject() ? TagParser.parseTag(nbt.toString()) : TagParser.parseTag(nbt.getAsString());
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            } catch (Exception e) {
                throw new JsonParseException("invalid nbt in " + json, e);
            }
        }
        return stack;
    }

    /** Forge {@code CraftingHelper.getItemStack(json, readNBT)}: {item, count, nbt} with the NBT read only when asked. */
    public static ItemStack getItemStack(JsonObject json, boolean readNbt) {
        if (!readNbt && json.has("nbt")) {
            json = json.deepCopy();
            json.remove("nbt");
        }
        return itemStackFromJson(json);
    }

    /** {@code Ingredient.merge(ingredients)}: one ingredient matching any of them. */
    public static net.minecraft.world.item.crafting.Ingredient merge(java.util.Collection<net.minecraft.world.item.crafting.Ingredient> ingredients) {
        return net.neoforged.neoforge.common.crafting.CompoundIngredient.of(ingredients.toArray(net.minecraft.world.item.crafting.Ingredient[]::new));
    }

    /** {@code AdvancementHolder.getDisplay()} (1.20.1 {@code Advancement.getDisplay()}) */
    public static net.minecraft.advancements.DisplayInfo getDisplay(net.minecraft.advancements.AdvancementHolder advancement) {
        return advancement.value().display().orElse(null);
    }

    /** {@code RecipeManager.byType(type)}: the recipes of the type by id (1.21.1 returns holders). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.Map byType(net.minecraft.world.item.crafting.RecipeManager manager, net.minecraft.world.item.crafting.RecipeType type) {
        java.util.Map out = new java.util.LinkedHashMap();
        for (Object o : manager.getAllRecipesFor(type)) {
            net.minecraft.world.item.crafting.RecipeHolder h = (net.minecraft.world.item.crafting.RecipeHolder) o;
            out.put(h.id(), h.value());
        }
        return out;
    }
}
