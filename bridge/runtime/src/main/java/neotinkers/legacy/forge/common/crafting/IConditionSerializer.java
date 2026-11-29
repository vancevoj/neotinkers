package neotinkers.legacy.forge.common.crafting;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Forge's {@code IConditionSerializer}: JSON for a recipe condition. NeoForge conditions are map codecs instead. */
public interface IConditionSerializer<T extends ICondition> {
    void write(JsonObject json, T value);

    T read(JsonObject json);

    ResourceLocation getID();

    default JsonObject getJson(T value) {
        JsonObject json = new JsonObject();
        write(json, value);
        json.addProperty("type", getID().toString());
        return json;
    }
}
