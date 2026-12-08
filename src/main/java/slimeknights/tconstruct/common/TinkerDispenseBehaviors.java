package slimeknights.tconstruct.common;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.gadgets.TinkerGadgets;
import slimeknights.tconstruct.gadgets.entity.DispenseFancyArmorStand;
import slimeknights.tconstruct.gadgets.item.ShootProjectileDispenserBehavior;
import slimeknights.tconstruct.shared.block.PlaceBlockDispenserBehavior;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.tools.TinkerTools;
import slimeknights.tconstruct.tools.logic.ModifiableArrowDispenserBehavior;
import slimeknights.tconstruct.tools.logic.ModifiableShurikenDispenserBehavior;
import slimeknights.tconstruct.world.TinkerWorld;

import java.util.List;

/**
 * Dispenser behaviors. Since 26.4 dispensers are data driven: behavior types are registered here, behavior lists are data pack
 * entries ({@code data/tconstruct/dispense_behavior}) generated from {@link #bootstrap(BootstrapContext)}, and items select a list
 * through the dispense behavior component, set in {@link #modifyComponents(ModifyDefaultComponentsEvent)}.
 * Tinkers' buckets use the vanilla filled bucket behavior, set by Mantle.
 */
public final class TinkerDispenseBehaviors {
  private TinkerDispenseBehaviors() {}

  private static final DeferredRegister<MapCodec<? extends DispenseBehavior>> TYPES = DeferredRegister.create(Registries.DISPENSE_BEHAVIOR_TYPE, TConstruct.MOD_ID);
  static {
    TYPES.register("place_block", () -> PlaceBlockDispenserBehavior.CODEC);
    TYPES.register("shoot_projectile", () -> ShootProjectileDispenserBehavior.CODEC);
    TYPES.register("fancy_armor_stand", () -> DispenseFancyArmorStand.CODEC);
    TYPES.register("modifiable_arrow", () -> ModifiableArrowDispenserBehavior.CODEC);
    TYPES.register("modifiable_shuriken", () -> ModifiableShurikenDispenserBehavior.CODEC);
  }

  /* Behavior lists */
  public static final ResourceKey<List<DispenseBehavior>> PLACE_BLOCK = key("place_block");
  public static final ResourceKey<List<DispenseBehavior>> GLOW_BALL = key("glow_ball");
  public static final ResourceKey<List<DispenseBehavior>> EFLN = key("efln");
  public static final ResourceKey<List<DispenseBehavior>> FLINT_SHURIKEN = key("flint_shuriken");
  public static final ResourceKey<List<DispenseBehavior>> QUARTZ_SHURIKEN = key("quartz_shuriken");
  public static final ResourceKey<List<DispenseBehavior>> FANCY_ARMOR_STAND = key("fancy_armor_stand");
  public static final ResourceKey<List<DispenseBehavior>> MODIFIABLE_ARROW = key("modifiable_arrow");
  public static final ResourceKey<List<DispenseBehavior>> MODIFIABLE_SHURIKEN = key("modifiable_shuriken");

  private static ResourceKey<List<DispenseBehavior>> key(String name) {
    return ResourceKey.create(Registries.DISPENSE_BEHAVIOR, TConstruct.getResource(name));
  }

  /** Registers the behavior types and the item component listener */
  public static void register(IEventBus bus) {
    TYPES.register(bus);
    bus.addListener(TinkerDispenseBehaviors::modifyComponents);
  }

  /** Sets the dispense behavior component on Tinkers' items */
  private static void modifyComponents(ModifyDefaultComponentsEvent event) {
    // seared and scorched tanks keep their fluid when dispensed
    TinkerSmeltery.searedTank.forEach(block -> dispensed(event, block, PLACE_BLOCK));
    TinkerSmeltery.scorchedTank.forEach(block -> dispensed(event, block, PLACE_BLOCK));
    dispensed(event, TinkerGadgets.glowBall, GLOW_BALL);
    dispensed(event, TinkerGadgets.efln, EFLN);
    dispensed(event, TinkerGadgets.flintShuriken, FLINT_SHURIKEN);
    dispensed(event, TinkerGadgets.quartzShuriken, QUARTZ_SHURIKEN);
    TinkerGadgets.armorStand.forEach(item -> dispensed(event, item, FANCY_ARMOR_STAND));
    dispensed(event, TinkerTools.arrow, MODIFIABLE_ARROW);
    dispensed(event, TinkerTools.shuriken, MODIFIABLE_SHURIKEN);
    dispensed(event, TinkerTools.throwingAxe, MODIFIABLE_SHURIKEN);
    // heads are equipped like vanilla heads
    TinkerWorld.heads.forEach(head -> dispensed(event, head, DispenseBehaviorIds.EQUIPMENT));
  }

  /** Sets the dispense behavior of the item to the given behavior list */
  private static void dispensed(ModifyDefaultComponentsEvent event, ItemLike item, ResourceKey<List<DispenseBehavior>> behavior) {
    event.modify(item, (DataComponentMap.Builder components, HolderLookup.Provider context, Item ignored) -> components.set(DataComponents.DISPENSE_BEHAVIOR, context.getOrThrow(behavior)));
  }

  /** Generates the behavior lists */
  public static void bootstrap(BootstrapContext<List<DispenseBehavior>> context) {
    context.register(PLACE_BLOCK, List.of(PlaceBlockDispenserBehavior.INSTANCE));
    context.register(GLOW_BALL, List.of(new ShootProjectileDispenserBehavior(TinkerGadgets.glowBallEntity.get())));
    context.register(EFLN, List.of(new ShootProjectileDispenserBehavior(TinkerGadgets.eflnEntity.get())));
    context.register(FLINT_SHURIKEN, List.of(new ShootProjectileDispenserBehavior(TinkerGadgets.flintShurikenEntity.get())));
    context.register(QUARTZ_SHURIKEN, List.of(new ShootProjectileDispenserBehavior(TinkerGadgets.quartzShurikenEntity.get())));
    context.register(FANCY_ARMOR_STAND, List.of(DispenseFancyArmorStand.INSTANCE));
    context.register(MODIFIABLE_ARROW, List.of(ModifiableArrowDispenserBehavior.INSTANCE));
    context.register(MODIFIABLE_SHURIKEN, List.of(ModifiableShurikenDispenserBehavior.INSTANCE));
  }
}
