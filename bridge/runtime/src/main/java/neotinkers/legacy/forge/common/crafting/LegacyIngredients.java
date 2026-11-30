package neotinkers.legacy.forge.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Forge 1.20.1's custom ingredient registry ({@code CraftingHelper.register(id, serializer)}) on NeoForge's ingredient
 * types. Forge took serializers at any time, and addons often register in common setup; NeoForge's ingredient types
 * close with the other registries before that. So the bridge registers a type for every id an addon passes there, found
 * when the addon was translated (listed in {@link #IDS_RESOURCE}), and the type uses whatever serializer the addon
 * registers under that id later. Recipes are read after setup, as on Forge.
 */
public final class LegacyIngredients {
    public static final String IDS_RESOURCE = "META-INF/neotinkers-legacy/ingredient-types.txt";
    private static final Map<ResourceLocation, LegacyIngredientSerializer<?>> SERIALIZERS = new ConcurrentHashMap<>();
    private static final Map<LegacyIngredientSerializer<?>, ResourceLocation> IDS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IngredientType<Custom>> TYPES = new ConcurrentHashMap<>();

    private LegacyIngredients() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, LegacyIngredients::registerTypes);
    }

    /** Forge {@code CraftingHelper.register(id, serializer)} */
    public static <T extends LegacyIngredientSerializer<?>> T register(ResourceLocation id, T serializer) {
        if (SERIALIZERS.putIfAbsent(id, serializer) != null && SERIALIZERS.get(id) != serializer) {
            throw new IllegalStateException("Duplicate recipe ingredient serializer: " + id);
        }
        IDS.put(serializer, id);
        return serializer;
    }

    static Custom custom(LegacyAbstractIngredient ingredient) {
        return new Custom(ingredient);
    }

    private static void registerTypes(RegisterEvent event) {
        if (!event.getRegistryKey().equals(NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
            return;
        }
        Set<ResourceLocation> ids = new LinkedHashSet<>(SERIALIZERS.keySet());
        for (var file : ModList.get().getModFiles()) {
            Path list = file.getFile().findResource(IDS_RESOURCE);
            if (Files.isRegularFile(list)) {
                try {
                    for (String line : Files.readAllLines(list)) {
                        if (!line.isBlank()) {
                            ids.add(ResourceLocation.parse(line.trim()));
                        }
                    }
                } catch (java.io.IOException e) {
                    neotinkers.legacy.LegacyRuntime.LOG.warn("Could not read {} of {}: {}", IDS_RESOURCE, file.getFile().getFileName(), e.toString());
                }
            }
        }
        event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, helper -> {
            for (ResourceLocation id : ids) {
                IngredientType<Custom> type = new IngredientType<>(codec(id), streamCodec(id));
                TYPES.put(id, type);
                helper.register(id, type);
            }
        });
    }

    private static LegacyIngredientSerializer<?> serializer(ResourceLocation id) {
        LegacyIngredientSerializer<?> s = SERIALIZERS.get(id);
        if (s == null) {
            throw new IllegalStateException("No recipe ingredient serializer was registered for " + id);
        }
        return s;
    }

    /** JSON form: the addon's serializer reads the whole object, type included, as Forge's ingredient reader passed it */
    private static MapCodec<Custom> codec(ResourceLocation id) {
        return new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }

            @Override
            public <T> DataResult<Custom> decode(DynamicOps<T> ops, MapLike<T> input) {
                try {
                    JsonObject json = new JsonObject();
                    json.addProperty("type", id.toString());
                    input.entries().forEach(e -> ops.getStringValue(e.getFirst()).result()
                            .ifPresent(k -> json.add(k, ops.convertTo(JsonOps.INSTANCE, e.getSecond()))));
                    return DataResult.success(new Custom(serializer(id).parse(json)));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "Could not read ingredient " + id + ": " + e.getMessage());
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(Custom input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                JsonElement json = input.legacy().toJson();
                if (json != null && json.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
                        if (!e.getKey().equals("type")) {
                            prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                        }
                    }
                }
                return prefix;
            }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static StreamCodec<RegistryFriendlyByteBuf, Custom> streamCodec(ResourceLocation id) {
        return StreamCodec.of((buf, value) -> ((LegacyIngredientSerializer) serializer(id)).write(buf, value.legacy()),
                buf -> new Custom(serializer(id).parse(buf)));
    }

    /** The addon's ingredient as NeoForge sees it */
    public record Custom(LegacyAbstractIngredient legacy) implements ICustomIngredient {
        @Override
        public boolean test(ItemStack stack) {
            return legacy.test(stack);
        }

        @Override
        public Stream<ItemStack> getItems() {
            return Arrays.stream(legacy.getItems());
        }

        @Override
        public boolean isSimple() {
            return legacy.isSimple();
        }

        @Override
        public IngredientType<?> getType() {
            ResourceLocation id = IDS.get(legacy.getSerializer());
            IngredientType<Custom> type = id == null ? null : TYPES.get(id);
            if (type == null) {
                throw new IllegalStateException("Recipe ingredient " + legacy.getClass().getName() + " has no registered type");
            }
            return type;
        }
    }
}
