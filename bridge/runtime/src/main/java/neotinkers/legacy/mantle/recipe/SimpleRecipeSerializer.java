package neotinkers.legacy.mantle.recipe;

import com.google.gson.JsonObject;
import neotinkers.legacy.mc.LegacyRecipeSerializer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

import java.util.function.Function;

/** Mantle 1.20.1's {@code SimpleRecipeSerializer}: a recipe with no data besides its id (Neo Mantle has none). */
public class SimpleRecipeSerializer<T extends Recipe<?>> implements LegacyRecipeSerializer<T> {
    private final Function<ResourceLocation, T> factory;

    public SimpleRecipeSerializer(Function<ResourceLocation, T> factory) {
        this.factory = factory;
    }

    @Override
    public T fromJson(ResourceLocation id, JsonObject json) {
        return factory.apply(id);
    }

    @Override
    public T fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        return factory.apply(id);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, T recipe) {
    }
}
