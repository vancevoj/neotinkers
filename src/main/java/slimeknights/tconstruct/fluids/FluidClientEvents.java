package slimeknights.tconstruct.fluids;

import net.neoforged.neoforge.registries.RegisterEvent;
import slimeknights.tconstruct.library.client.ClientRegistration;
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.neoforge.client.registries.NeoForgeClientRegistries;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.minecraft.core.TypedInstance;
import net.minecraft.core.component.DataComponentGetter;
import slimeknights.mantle.fluid.texture.FluidTextureManager;
import slimeknights.mantle.registration.object.FlowingFluidObject;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.ClientEventBase;
import slimeknights.tconstruct.library.client.model.FluidContainerModel;

@EventBusSubscriber(modid = TConstruct.MOD_ID, value = Dist.CLIENT)
public class FluidClientEvents extends ClientEventBase {
  /**
   * Registers fluid models. Mantle registers models for its own fluid types at the lowest priority and skips fluids that already have one,
   * so the models here replace those for the listed fluids.
   */
  @SubscribeEvent
  static void registerFluidModels(RegisterFluidModelsEvent event) {
    // the fluid render layer comes from the fluid model since 26.1, so force the translucent layer through the materials
    registerTranslucent(event, TinkerFluids.honey);
    // slime
    registerTranslucent(event, TinkerFluids.earthSlime);
    registerTranslucent(event, TinkerFluids.skySlime);
    registerTranslucent(event, TinkerFluids.enderSlime);
    // molten
    registerTranslucent(event, TinkerFluids.moltenDiamond);
    registerTranslucent(event, TinkerFluids.moltenEmerald);
    registerTranslucent(event, TinkerFluids.moltenGlass);
    registerTranslucent(event, TinkerFluids.liquidSoul);
    registerTranslucent(event, TinkerFluids.moltenSoulsteel);
    registerTranslucent(event, TinkerFluids.moltenAmethyst);

    // potion is tinted from the potion contents, registered before Mantle registers its default model
    event.register(TinkerFluids.potion.get(), FluidTextureManager.createModel(TinkerFluids.potion.get(), new PotionTint(TinkerFluids.potion.get())));
  }

  // client extensions (camera overlay and fog) for potion and ichor come from Mantle: both are Mantle fluids, and ichor is inverted

  @SubscribeEvent
  static void registerModelLoaders(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, NeoForgeClientRegistries.Keys.UNBAKED_MODEL_LOADER);
    if (event == null) return;
    event.register(TConstruct.getResource("fluid_container"), FluidContainerModel.LOADER);
  }

  @SubscribeEvent
  static void registerItemModels(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.ITEM_MODEL_TYPE);
    if (event == null) return;
    event.register(FluidContainerModel.Unbaked.ID, FluidContainerModel.Unbaked.MAP_CODEC);
  }

  /** Registers a fluid model for the given fluid that renders in the translucent layer */
  private static void registerTranslucent(RegisterFluidModelsEvent event, FlowingFluidObject<?> fluid) {
    // since 26.4 still and flowing are one fluid
    event.register(fluid.get(), translucent(FluidTextureManager.createModel(fluid.get())));
  }

  /** Copies the given model, forcing all materials to be translucent */
  private static FluidModel.Unbaked translucent(FluidModel.Unbaked model) {
    Material overlay = model.overlayMaterial();
    return new FluidModel.Unbaked(
      model.stillMaterial().withForceTranslucent(true),
      model.flowingMaterial().withForceTranslucent(true),
      overlay == null ? null : overlay.withForceTranslucent(true),
      model.fluidTintSource(), model.customRenderer());
  }

  /**
   * Tint for the potion fluid, using the color from {@link PotionContents#getColor()} on fluid stacks.
   * @param fluid  Potion fluid, used for the fallback color from its fluid texture
   */
  private record PotionTint(Fluid fluid) implements FluidTintSource {
    @Override
    public int color(FluidState state) {
      return FluidTextureManager.getColor(fluid);
    }

    @Override
    public <T extends TypedInstance<Fluid> & DataComponentGetter> int colorAsStack(T stack) {
      PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
      if (contents == null || contents == PotionContents.EMPTY) {
        return color(stack.typeHolder().value().defaultFluidState());
      }
      if (contents.customColor().isPresent()) {
        return contents.customColor().get() | 0xFF000000;
      }
      return contents.getColor() | 0xFF000000;
    }
  }
}
