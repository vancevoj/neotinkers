package neotinkers.legacy.forge.common.crafting;

import com.google.gson.JsonElement;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.Nullable;
import java.util.stream.Stream;

/**
 * Forge 1.20.1's {@code AbstractIngredient}: a custom ingredient class. 1.21.1's Ingredient is final, so the addon's
 * ingredient is a plain object that NeoForge sees through {@link LegacyIngredients} as a custom ingredient (its JSON and
 * network forms come from the addon's serializer, as on Forge).
 */
public abstract class LegacyAbstractIngredient {
    protected LegacyAbstractIngredient() {
    }

    /** Forge passed the vanilla values (custom ingredients usually pass none); the addon's own methods answer */
    protected LegacyAbstractIngredient(Stream<?> values) {
    }

    public boolean test(@Nullable ItemStack stack) {
        return false;
    }

    public ItemStack[] getItems() {
        return new ItemStack[0];
    }

    public boolean isEmpty() {
        return getItems().length == 0;
    }

    public abstract boolean isSimple();

    public abstract LegacyIngredientSerializer<? extends LegacyAbstractIngredient> getSerializer();

    public abstract JsonElement toJson();

    /** This ingredient as a 1.21.1 ingredient */
    public Ingredient toVanilla() {
        return new Ingredient(LegacyIngredients.custom(this));
    }
}
