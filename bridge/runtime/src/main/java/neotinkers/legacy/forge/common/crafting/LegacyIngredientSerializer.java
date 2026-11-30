package neotinkers.legacy.forge.common.crafting;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;

/** Forge 1.20.1's {@code IIngredientSerializer}: JSON and network forms of a custom ingredient. */
public interface LegacyIngredientSerializer<T extends LegacyAbstractIngredient> {
    T parse(JsonObject json);

    T parse(FriendlyByteBuf buffer);

    void write(FriendlyByteBuf buffer, T ingredient);
}
