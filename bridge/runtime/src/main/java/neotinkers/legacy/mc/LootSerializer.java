package neotinkers.legacy.mc;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;

/** Minecraft 1.20.1's loot {@code Serializer}: JSON for loot conditions and functions; 1.21.1 uses map codecs. */
public interface LootSerializer<T> {
    void serialize(JsonObject json, T value, JsonSerializationContext context);

    T deserialize(JsonObject json, JsonDeserializationContext context);
}
