package neotinkers.legacy.forge.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.StatType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Forge's {@code net.minecraftforge.registries.ForgeRegistries}: one {@link IForgeRegistry} per registry, here
 * {@link LegacyRegistry} views over {@link BuiltInRegistries} and {@link NeoForgeRegistries}. Registries that are data
 * driven in 1.21.1 (enchantments, biomes, painting variants) read the registry access of the running game, and cannot
 * be registered to from code (a {@code DeferredRegister} for them never fires, as in vanilla 1.21.1).
 */
public final class ForgeRegistries {
    private ForgeRegistries() {
    }

    public static final IForgeRegistry<Block> BLOCKS = builtin(Registries.BLOCK, BuiltInRegistries.BLOCK);
    public static final IForgeRegistry<Fluid> FLUIDS = builtin(Registries.FLUID, BuiltInRegistries.FLUID);
    public static final IForgeRegistry<Item> ITEMS = builtin(Registries.ITEM, BuiltInRegistries.ITEM);
    public static final IForgeRegistry<MobEffect> MOB_EFFECTS = builtin(Registries.MOB_EFFECT, BuiltInRegistries.MOB_EFFECT);
    public static final IForgeRegistry<SoundEvent> SOUND_EVENTS = builtin(Registries.SOUND_EVENT, BuiltInRegistries.SOUND_EVENT);
    public static final IForgeRegistry<Potion> POTIONS = builtin(Registries.POTION, BuiltInRegistries.POTION);
    public static final IForgeRegistry<Enchantment> ENCHANTMENTS = dynamic(Registries.ENCHANTMENT);
    public static final IForgeRegistry<EntityType<?>> ENTITY_TYPES = builtin(Registries.ENTITY_TYPE, BuiltInRegistries.ENTITY_TYPE);
    public static final IForgeRegistry<BlockEntityType<?>> BLOCK_ENTITY_TYPES = builtin(Registries.BLOCK_ENTITY_TYPE, BuiltInRegistries.BLOCK_ENTITY_TYPE);
    public static final IForgeRegistry<ParticleType<?>> PARTICLE_TYPES = builtin(Registries.PARTICLE_TYPE, BuiltInRegistries.PARTICLE_TYPE);
    public static final IForgeRegistry<MenuType<?>> MENU_TYPES = builtin(Registries.MENU, BuiltInRegistries.MENU);
    public static final IForgeRegistry<PaintingVariant> PAINTING_VARIANTS = dynamic(Registries.PAINTING_VARIANT);
    public static final IForgeRegistry<RecipeType<?>> RECIPE_TYPES = builtin(Registries.RECIPE_TYPE, BuiltInRegistries.RECIPE_TYPE);
    public static final IForgeRegistry<RecipeSerializer<?>> RECIPE_SERIALIZERS = builtin(Registries.RECIPE_SERIALIZER, BuiltInRegistries.RECIPE_SERIALIZER);
    public static final IForgeRegistry<Attribute> ATTRIBUTES = builtin(Registries.ATTRIBUTE, BuiltInRegistries.ATTRIBUTE);
    public static final IForgeRegistry<StatType<?>> STAT_TYPES = builtin(Registries.STAT_TYPE, BuiltInRegistries.STAT_TYPE);
    public static final IForgeRegistry<VillagerProfession> VILLAGER_PROFESSIONS = builtin(Registries.VILLAGER_PROFESSION, BuiltInRegistries.VILLAGER_PROFESSION);
    public static final IForgeRegistry<PoiType> POI_TYPES = builtin(Registries.POINT_OF_INTEREST_TYPE, BuiltInRegistries.POINT_OF_INTEREST_TYPE);
    public static final IForgeRegistry<MemoryModuleType<?>> MEMORY_MODULE_TYPES = builtin(Registries.MEMORY_MODULE_TYPE, BuiltInRegistries.MEMORY_MODULE_TYPE);
    public static final IForgeRegistry<SensorType<?>> SENSOR_TYPES = builtin(Registries.SENSOR_TYPE, BuiltInRegistries.SENSOR_TYPE);
    public static final IForgeRegistry<Schedule> SCHEDULES = builtin(Registries.SCHEDULE, BuiltInRegistries.SCHEDULE);
    public static final IForgeRegistry<Activity> ACTIVITIES = builtin(Registries.ACTIVITY, BuiltInRegistries.ACTIVITY);
    public static final IForgeRegistry<WorldCarver<?>> WORLD_CARVERS = builtin(Registries.CARVER, BuiltInRegistries.CARVER);
    public static final IForgeRegistry<Feature<?>> FEATURES = builtin(Registries.FEATURE, BuiltInRegistries.FEATURE);
    public static final IForgeRegistry<BlockStateProviderType<?>> BLOCK_STATE_PROVIDER_TYPES = builtin(Registries.BLOCK_STATE_PROVIDER_TYPE, BuiltInRegistries.BLOCKSTATE_PROVIDER_TYPE);
    public static final IForgeRegistry<FoliagePlacerType<?>> FOLIAGE_PLACER_TYPES = builtin(Registries.FOLIAGE_PLACER_TYPE, BuiltInRegistries.FOLIAGE_PLACER_TYPE);
    public static final IForgeRegistry<TreeDecoratorType<?>> TREE_DECORATOR_TYPES = builtin(Registries.TREE_DECORATOR_TYPE, BuiltInRegistries.TREE_DECORATOR_TYPE);
    public static final IForgeRegistry<Biome> BIOMES = dynamic(Registries.BIOME);
    public static final IForgeRegistry<FluidType> FLUID_TYPES = builtin(NeoForgeRegistries.Keys.FLUID_TYPES, NeoForgeRegistries.FLUID_TYPES);

    private static <V> IForgeRegistry<V> builtin(ResourceKey<Registry<V>> key, Registry<V> registry) {
        return new LegacyRegistry<>(key, () -> registry);
    }

    private static <V> IForgeRegistry<V> dynamic(ResourceKey<Registry<V>> key) {
        return new LegacyRegistry<>(key, () -> LegacyRegistryAccess.current().registryOrThrow(key));
    }

    /** Forge's {@code ForgeRegistries.Keys}: the registry keys, which are the vanilla and NeoForge ones. */
    public static final class Keys {
        private Keys() {
        }

        public static final ResourceKey<Registry<Block>> BLOCKS = Registries.BLOCK;
        public static final ResourceKey<Registry<Fluid>> FLUIDS = Registries.FLUID;
        public static final ResourceKey<Registry<Item>> ITEMS = Registries.ITEM;
        public static final ResourceKey<Registry<MobEffect>> MOB_EFFECTS = Registries.MOB_EFFECT;
        public static final ResourceKey<Registry<Potion>> POTIONS = Registries.POTION;
        public static final ResourceKey<Registry<Attribute>> ATTRIBUTES = Registries.ATTRIBUTE;
        public static final ResourceKey<Registry<StatType<?>>> STAT_TYPES = Registries.STAT_TYPE;
        public static final ResourceKey<Registry<SoundEvent>> SOUND_EVENTS = Registries.SOUND_EVENT;
        public static final ResourceKey<Registry<Enchantment>> ENCHANTMENTS = Registries.ENCHANTMENT;
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS = NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS;
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.world.BiomeModifier>>> BIOME_MODIFIER_SERIALIZERS = NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS;
        public static final ResourceKey<Registry<net.neoforged.neoforge.common.world.BiomeModifier>> BIOME_MODIFIERS = NeoForgeRegistries.Keys.BIOME_MODIFIERS;
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>>> CONDITION_SERIALIZERS = NeoForgeRegistries.Keys.CONDITION_CODECS;
        public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPES = Registries.ENTITY_TYPE;
        public static final ResourceKey<Registry<PaintingVariant>> PAINTING_VARIANTS = Registries.PAINTING_VARIANT;
        public static final ResourceKey<Registry<ParticleType<?>>> PARTICLE_TYPES = Registries.PARTICLE_TYPE;
        public static final ResourceKey<Registry<MenuType<?>>> MENU_TYPES = Registries.MENU;
        public static final ResourceKey<Registry<BlockEntityType<?>>> BLOCK_ENTITY_TYPES = Registries.BLOCK_ENTITY_TYPE;
        public static final ResourceKey<Registry<RecipeType<?>>> RECIPE_TYPES = Registries.RECIPE_TYPE;
        public static final ResourceKey<Registry<RecipeSerializer<?>>> RECIPE_SERIALIZERS = Registries.RECIPE_SERIALIZER;
        public static final ResourceKey<Registry<VillagerProfession>> VILLAGER_PROFESSIONS = Registries.VILLAGER_PROFESSION;
        public static final ResourceKey<Registry<PoiType>> POI_TYPES = Registries.POINT_OF_INTEREST_TYPE;
        public static final ResourceKey<Registry<MemoryModuleType<?>>> MEMORY_MODULE_TYPES = Registries.MEMORY_MODULE_TYPE;
        public static final ResourceKey<Registry<SensorType<?>>> SENSOR_TYPES = Registries.SENSOR_TYPE;
        public static final ResourceKey<Registry<Schedule>> SCHEDULES = Registries.SCHEDULE;
        public static final ResourceKey<Registry<Activity>> ACTIVITIES = Registries.ACTIVITY;
        public static final ResourceKey<Registry<WorldCarver<?>>> WORLD_CARVERS = Registries.CARVER;
        public static final ResourceKey<Registry<Feature<?>>> FEATURES = Registries.FEATURE;
        public static final ResourceKey<Registry<BlockStateProviderType<?>>> BLOCK_STATE_PROVIDER_TYPES = Registries.BLOCK_STATE_PROVIDER_TYPE;
        public static final ResourceKey<Registry<FoliagePlacerType<?>>> FOLIAGE_PLACER_TYPES = Registries.FOLIAGE_PLACER_TYPE;
        public static final ResourceKey<Registry<TreeDecoratorType<?>>> TREE_DECORATOR_TYPES = Registries.TREE_DECORATOR_TYPE;
        public static final ResourceKey<Registry<Biome>> BIOMES = Registries.BIOME;
        public static final ResourceKey<Registry<FluidType>> FLUID_TYPES = NeoForgeRegistries.Keys.FLUID_TYPES;
    }
}
