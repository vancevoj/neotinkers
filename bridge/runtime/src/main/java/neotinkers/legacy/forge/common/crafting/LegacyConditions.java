package neotinkers.legacy.forge.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import neotinkers.legacy.LegacyRuntime;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Forge recipe conditions on NeoForge: each 1.20.1 condition serializer becomes a map codec in NeoForge's condition
 * codec registry (registered when that registry opens), and a 1.20.1 condition's {@code codec()} is the one of its id.
 */
public final class LegacyConditions {
    private static final Map<ResourceLocation, MapCodec<ICondition>> CODECS = new ConcurrentHashMap<>();
    private static volatile boolean registered;

    private LegacyConditions() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, e -> {
            if (!e.getRegistryKey().equals(NeoForgeRegistries.Keys.CONDITION_CODECS)) {
                return;
            }
            CODECS.forEach((id, codec) -> e.register(NeoForgeRegistries.Keys.CONDITION_CODECS, id, () -> codec));
            registered = true;
        });
    }

    /** Forge's {@code CraftingHelper.register(serializer)} */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IConditionSerializer register(IConditionSerializer serializer) {
        ResourceLocation id = serializer.getID();
        CODECS.put(id, codec(serializer));
        if (registered) {
            LegacyRuntime.LOG.warn("Recipe condition {} was registered after NeoForge's condition registry closed; recipes using it will not load", id);
        }
        return serializer;
    }

    /** {@code codec()} of a 1.20.1 condition: the codec registered for its id */
    public static MapCodec<? extends ICondition> codecOf(ICondition condition) {
        ResourceLocation id = idOf(condition);
        MapCodec<ICondition> codec = id == null ? null : CODECS.get(id);
        if (codec != null) {
            return codec;
        }
        ResourceLocation missing = id;
        return MapCodec.unit(() -> {
            throw new IllegalStateException("no serializer registered for recipe condition " + missing);
        });
    }

    private static ResourceLocation idOf(ICondition condition) {
        try {
            Method m = condition.getClass().getMethod("getID");
            return (ResourceLocation) m.invoke(condition);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static MapCodec<ICondition> codec(IConditionSerializer<ICondition> serializer) {
        return new MapCodec<>() {
            @Override
            public <O> Stream<O> keys(DynamicOps<O> ops) {
                return Stream.empty();
            }

            @Override
            public <O> DataResult<ICondition> decode(DynamicOps<O> ops, MapLike<O> input) {
                JsonObject json = new JsonObject();
                input.entries().forEach(p -> ops.getStringValue(p.getFirst()).result()
                        .ifPresent(key -> json.add(key, ops.convertTo(JsonOps.INSTANCE, p.getSecond()))));
                try {
                    return DataResult.success(serializer.read(json));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "condition " + serializer.getID() + ": " + e);
                }
            }

            @Override
            public <O> RecordBuilder<O> encode(ICondition input, DynamicOps<O> ops, RecordBuilder<O> prefix) {
                JsonObject json = new JsonObject();
                try {
                    serializer.write(json, input);
                } catch (RuntimeException e) {
                    return prefix.withErrorsFrom(DataResult.error(() -> "condition " + serializer.getID() + ": " + e));
                }
                for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                    if (!entry.getKey().equals("type")) {
                        prefix.add(entry.getKey(), JsonOps.INSTANCE.convertTo(ops, entry.getValue()));
                    }
                }
                return prefix;
            }
        };
    }
}
