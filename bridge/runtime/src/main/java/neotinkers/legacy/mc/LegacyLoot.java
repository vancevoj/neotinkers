package neotinkers.legacy.mc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import java.util.Map;
import java.util.stream.Stream;

/** Loot table ids that became ResourceKeys in 1.21.1. */
public final class LegacyLoot {
    private LegacyLoot() {
    }

    public static final ResourceLocation EMPTY = BuiltInLootTables.EMPTY.location();

    public static ResourceLocation getLootTable(Block block) {
        return block.getLootTable().location();
    }

    private static final Gson GSON = new GsonBuilder().create();

    /** A map codec over a 1.20.1 loot serializer (nested objects go through plain Gson) */
    public static <T> MapCodec<T> codec(LootSerializer<T> serializer) {
        return new MapCodec<>() {
            @Override
            public <O> Stream<O> keys(DynamicOps<O> ops) {
                return Stream.empty();
            }

            @Override
            public <O> DataResult<T> decode(DynamicOps<O> ops, MapLike<O> input) {
                JsonObject json = new JsonObject();
                input.entries().forEach(p -> ops.getStringValue(p.getFirst()).result()
                        .ifPresent(key -> json.add(key, ops.convertTo(JsonOps.INSTANCE, p.getSecond()))));
                try {
                    return DataResult.success(serializer.deserialize(json, GSON::fromJson));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "1.20.1 loot serializer failed: " + e);
                }
            }

            @Override
            public <O> RecordBuilder<O> encode(T input, DynamicOps<O> ops, RecordBuilder<O> prefix) {
                JsonObject json = new JsonObject();
                try {
                    serializer.serialize(json, input, new JsonSerializationContext() {
                        @Override
                        public JsonElement serialize(Object src) {
                            return GSON.toJsonTree(src);
                        }

                        @Override
                        public JsonElement serialize(Object src, java.lang.reflect.Type type) {
                            return GSON.toJsonTree(src, type);
                        }
                    });
                } catch (RuntimeException e) {
                    return prefix.withErrorsFrom(DataResult.error(() -> "1.20.1 loot serializer failed: " + e));
                }
                for (Map.Entry<String, JsonElement> e : json.entrySet()) {
                    if (!e.getKey().equals("condition") && !e.getKey().equals("function")) {
                        prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                    }
                }
                return prefix;
            }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LootItemConditionType conditionType(LootSerializer serializer) {
        return new LootItemConditionType(codec(serializer));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LootItemFunctionType functionType(LootSerializer serializer) {
        return new LootItemFunctionType(codec(serializer));
    }

    /** 1.20.1 {@code LootContext.getResolver()}: loot tables of the context's server */
    public static LootDataManager getResolver(LootContext context) {
        return LootDataManager.of(context.getLevel().getServer());
    }

    public static LootContext create(LootContext.Builder builder, ResourceLocation randomSequence) {
        return builder.create(java.util.Optional.ofNullable(randomSequence));
    }
}
