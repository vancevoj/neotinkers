/*
 * Ported from JSON More 1.20.1 (https://github.com/Qikahome/JsonMore) by Qikahome, MIT license, to NeoForge 1.21.1,
 * JSON Things 0.13.7 and Neo Tinkers' by the Neo Tinkers' addon bridge. JSON More for 1.21.1 dropped its Tinkers and
 * Mantle parts; 1.20.1 JSON Things addons that use them (Tinkers' Useful Items) get them from here.
 */
package neotinkers.legacy.compat.jsonmore;

import dev.gigaherz.jsonthings.things.ThingRegistries;
import dev.gigaherz.jsonthings.things.parsers.ThingResourceManager;
import dev.gigaherz.jsonthings.things.serializers.FlexBlockType;
import dev.gigaherz.jsonthings.things.serializers.FlexItemType;
import neotinkers.legacy.LegacyRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import slimeknights.tconstruct.shared.block.PlaceBlockDispenserBehavior;
import slimeknights.tconstruct.smeltery.block.component.SearedTankBlock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registers JSON More 1.20.1's Tinkers and Mantle JSON Things types (fluid_tank block and item, copper_can, book,
 * material_stat_type things) when JSON More does not provide them, which JSON More for 1.21.1 does not.
 */
public final class JsonMoreTinkers {
    static final List<FlexFluidTankItem> TANK_ITEMS = new CopyOnWriteArrayList<>();
    static final List<FlexCanItem> CAN_ITEMS = new CopyOnWriteArrayList<>();
    private static MaterialStatTypeParser statTypes;

    private JsonMoreTinkers() {
    }

    public static void init(IEventBus modBus) {
        boolean ownTinkers = classExists("qikahome.jsonmore.tconstruct.TConstructPlugin");
        boolean ownMantle = classExists("qikahome.jsonmore.mantle.MantlePlugin");
        int added = 0;
        if (!ownTinkers) {
            if (absent(ThingRegistries.BLOCK_TYPES, "jsonmore:fluid_tank")) {
                FlexBlockType.<FlexFluidTankBlock>register("jsonmore:fluid_tank", data -> {
                    int capacity = GsonHelper.getAsInt(data, "capacity", 4000);
                    return (props, builder) -> {
                        props.isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                                .isViewBlocking((s, l, p) -> false).noOcclusion().lightLevel(SearedTankBlock.LIGHT_GETTER);
                        PushReaction push = builder.getPushReaction();
                        List<Property<?>> jsonProperties = builder.getProperties();
                        Map<Property<?>, Comparable<?>> defaults = builder.getPropertyDefaultValues();
                        return new FlexFluidTankBlock(props, capacity, defaults, push) {
                            @Override
                            protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> definition) {
                                super.createBlockStateDefinition(definition);
                                for (Property<?> property : jsonProperties) {
                                    try {
                                        definition.add(property);
                                    } catch (IllegalArgumentException e) {
                                        // already there
                                    }
                                }
                            }
                        };
                    };
                }, FlexBlockType.DefaultTypeProperties.builder().defaultLayer("cutout_mipped"));
                added++;
            }
            if (absent(ThingRegistries.ITEM_TYPES, "jsonmore:fluid_tank")) {
                FlexItemType.register("jsonmore:fluid_tank", data -> {
                    String places = GsonHelper.getAsString(data, "places", null);
                    boolean useBlockName = GsonHelper.getAsBoolean(data, "use_block_name", true);
                    boolean limitStackSize = GsonHelper.getAsBoolean(data, "limit_stack_size", true);
                    return (props, builder) -> new FlexFluidTankItem(places != null ? ResourceLocation.parse(places) : builder.getRegistryName(),
                            useBlockName, props, limitStackSize, builder);
                });
                added++;
            }
            if (absent(ThingRegistries.ITEM_TYPES, "jsonmore:copper_can")) {
                FlexItemType.register("jsonmore:copper_can", data -> {
                    int capacity = GsonHelper.getAsInt(data, "capacity", 90);
                    return (props, builder) -> new FlexCanItem(props, builder, capacity);
                });
                added++;
            }
            statTypes = ThingResourceManager.instance().registerParser(new MaterialStatTypeParser());
            modBus.addListener(JsonMoreTinkers::registerCapabilities);
            modBus.addListener(JsonMoreTinkers::commonSetup);
        }
        if (!ownMantle && absent(ThingRegistries.ITEM_TYPES, "jsonmore:book")) {
            FlexItemType.register("jsonmore:book", data -> {
                ResourceLocation bookId = ResourceLocation.parse(GsonHelper.getAsString(data, "book_id"));
                JsonMoreBooks.define(bookId, GsonHelper.getAsJsonArray(data, "book_data"));
                return (props, builder) -> new FlexBookItem(props, builder, bookId);
            });
            added++;
            if (FMLEnvironment.dist.isClient()) {
                modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(JsonMoreBooks::onClientSetup));
            }
        }
        // JSON More 1.21.1 (1.2.7b) has a jsonmore:gamerule recipe condition but never adds its condition register to the
        // mod bus, so the condition does not exist; 1.20.1 recipes need it (Tinkers' Useful Items). JSON More's own codec is
        // registered, last and only when nothing registered that id
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, JsonMoreTinkers::registerConditions);
        LegacyRuntime.LOG.info("JSON More 1.20.1 Tinkers and Mantle types for JSON Things: {} registered (JSON More's own: Tinkers {}, Mantle {})",
                added, ownTinkers, ownMantle);
    }

    private static boolean absent(net.minecraft.core.Registry<?> registry, String id) {
        return !registry.containsKey(ResourceLocation.parse(id));
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, JsonMoreTinkers.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static void registerConditions(net.neoforged.neoforge.registries.RegisterEvent event) {
        event.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS, helper -> {
            ResourceLocation id = ResourceLocation.parse("jsonmore:gamerule");
            if (net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS.containsKey(id)) {
                return;
            }
            try {
                Object codec = Class.forName("qikahome.jsonmore.minecraft.gamerule.GameRuleCondition", true, Thread.currentThread().getContextClassLoader())
                        .getField("CODEC").get(null);
                helper.register(id, (com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>) codec);
                LegacyRuntime.LOG.info("Registered JSON More's jsonmore:gamerule recipe condition");
            } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
                // a JSON More without the condition
            }
        });
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // 1.20.1 tank items held their tank as a fluid handler (TankItem.initCapabilities)
        if (!TANK_ITEMS.isEmpty()) {
            event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new slimeknights.tconstruct.smeltery.item.TankItemFluidHandler(
                    (slimeknights.tconstruct.smeltery.item.TankItem) stack.getItem(), stack), TANK_ITEMS.toArray(Item[]::new));
        }
        if (!CAN_ITEMS.isEmpty()) {
            event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new FlexCanItem.FluidHandler(stack, ((FlexCanItem) stack.getItem()).getCapacity()),
                    CAN_ITEMS.toArray(Item[]::new));
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (statTypes != null) {
                statTypes.registerAll();
            }
            for (FlexFluidTankItem item : TANK_ITEMS) {
                DispenserBlock.registerBehavior(item, PlaceBlockDispenserBehavior.INSTANCE);
            }
        });
    }
}
