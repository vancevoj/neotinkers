package neotinkers.legacy.mc;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * A 1.20.1 recipe serializer: JSON and network methods instead of codecs. Addon classes that implemented
 * {@code RecipeSerializer} implement this instead; its 1.21.1 codecs call the old methods.
 */
public interface LegacyRecipeSerializer<T extends Recipe<?>> extends RecipeSerializer<T> {
    T fromJson(ResourceLocation id, JsonObject json);

    T fromNetwork(ResourceLocation id, FriendlyByteBuf buf);

    void toNetwork(FriendlyByteBuf buf, T recipe);

    @Override
    default MapCodec<T> codec() {
        return LegacyRecipeCodecs.mapCodec(this);
    }

    @Override
    default StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
        return LegacyRecipeCodecs.streamCodec(this);
    }
}
