package neotinkers.legacy.mc;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Codecs over 1.20.1 recipe serializers. 1.21.1 decodes a recipe without its id (the RecipeHolder carries it), so the old
 * methods get a unique placeholder id; once the recipe manager has loaded, {@link #fixIds} puts the real id into the
 * recipe fields that hold a placeholder, so the addon's own {@code getId()} answers correctly again.
 */
public final class LegacyRecipeCodecs {
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final Set<ResourceLocation> PLACEHOLDERS = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private LegacyRecipeCodecs() {
    }

    static ResourceLocation placeholder() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("neotinkers_bridge", "pending_recipe_" + NEXT.incrementAndGet());
        PLACEHOLDERS.add(id);
        return id;
    }

    public static <T extends Recipe<?>> MapCodec<T> mapCodec(LegacyRecipeSerializer<T> serializer) {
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
                    T recipe = serializer.fromJson(placeholder(), json);
                    return recipe == null ? DataResult.error(() -> "the recipe serializer returned no recipe") : DataResult.success(recipe);
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "1.20.1 recipe serializer failed: " + e);
                }
            }

            @Override
            public <O> RecordBuilder<O> encode(T input, DynamicOps<O> ops, RecordBuilder<O> prefix) {
                return prefix.withErrorsFrom(DataResult.error(() -> "1.20.1 recipe serializers cannot write recipes as data"));
            }
        };
    }

    public static <T extends Recipe<?>> StreamCodec<RegistryFriendlyByteBuf, T> streamCodec(LegacyRecipeSerializer<T> serializer) {
        return StreamCodec.of((buf, recipe) -> serializer.toNetwork(buf, recipe), buf -> serializer.fromNetwork(placeholder(), buf));
    }

    /** A 1.20.1 codec that 1.21.1 wants as a map codec (record codecs are map codecs inside) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static MapCodec mapCodec(Codec codec) {
        if (codec instanceof MapCodec.MapCodecCodec<?> wrapped) {
            return wrapped.codec();
        }
        return codec.fieldOf("value");
    }

    /** Replaces placeholder ids in the loaded recipes' fields with their real ids. */
    public static void fixIds(RecipeManager manager) {
        if (manager == null || PLACEHOLDERS.isEmpty()) {
            return;
        }
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            Object recipe = holder.value();
            for (Class<?> c = recipe.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() != ResourceLocation.class || Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    try {
                        f.setAccessible(true);
                        Object value = f.get(recipe);
                        if (value != null && PLACEHOLDERS.contains(value)) {
                            f.set(recipe, holder.id());
                        }
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        // a field we may not touch: the recipe keeps its placeholder id
                    }
                }
            }
        }
    }
}
