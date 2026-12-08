package slimeknights.tconstruct.tools;

import net.neoforged.neoforge.registries.RegisterEvent;
import slimeknights.tconstruct.library.client.ClientRegistration;
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.neoforge.client.registries.NeoForgeClientRegistries;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import slimeknights.mantle.client.ResourceColorManager;
import slimeknights.mantle.client.SafeClientAccess;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.mantle.data.listener.ISafeManagerReloadListener;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.ClientEventBase;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.common.network.TinkerNetwork;
import slimeknights.tconstruct.library.client.armor.AbstractArmorModel;
import slimeknights.tconstruct.library.client.armor.ArmorModelManager;
import slimeknights.tconstruct.library.client.armor.texture.TrimArmorTextureSupplier;
import slimeknights.tconstruct.library.client.book.content.AbstractMaterialContent;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.client.model.DynamicTextureLoader;
import slimeknights.tconstruct.library.client.model.TinkerItemProperties;
import slimeknights.tconstruct.library.client.model.UniqueGuiModel;
import slimeknights.tconstruct.library.client.model.block.FluidTextureModel;
import slimeknights.tconstruct.library.client.model.block.TankModel;
import slimeknights.tconstruct.library.client.model.tools.MaterialBlockModel;
import slimeknights.tconstruct.library.client.model.tools.MaterialModel;
import slimeknights.tconstruct.library.client.model.tools.ToolModel;
import slimeknights.tconstruct.library.client.modifiers.DyedModifierModel;
import slimeknights.tconstruct.library.client.modifiers.FluidModifierModel;
import slimeknights.tconstruct.library.client.modifiers.MaterialModifierModel;
import slimeknights.tconstruct.library.client.modifiers.ModifierModelManager;
import slimeknights.tconstruct.library.client.modifiers.ModifierModelManager.ModifierModelRegistrationEvent;
import slimeknights.tconstruct.library.client.modifiers.ModifierModelMapManager;
import slimeknights.tconstruct.library.client.modifiers.NormalModifierModel;
import slimeknights.tconstruct.library.client.modifiers.PotionModifierModel;
import slimeknights.tconstruct.library.client.modifiers.TankModifierModel;
import slimeknights.tconstruct.library.client.modifiers.TrimModifierModel;
import slimeknights.tconstruct.library.client.particle.AttackParticle;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.modifiers.modules.technical.ArmorStatModule;
import slimeknights.tconstruct.library.tools.capability.TinkerDataKeys;
import slimeknights.tconstruct.library.tools.item.IClientExtensionItem;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.stat.ToolStats;
import slimeknights.tconstruct.library.utils.HarvestTiers;
import slimeknights.tconstruct.library.utils.Util;
import slimeknights.tconstruct.shared.TinkerAttributes;
import slimeknights.tconstruct.shared.TinkerEffects;
import slimeknights.tconstruct.tools.client.CrystalshotRenderer;
import slimeknights.tconstruct.tools.client.FluidEffectProjectileRenderer;
import slimeknights.tconstruct.tools.client.OverslimeModifierModel;
import slimeknights.tconstruct.tools.client.ShieldBannerModifierSpriteSource;
import slimeknights.tconstruct.tools.client.SlimeskullArmorModel;
import slimeknights.tconstruct.tools.client.ToolContainerScreen;
import slimeknights.tconstruct.tools.client.material.CombatFishingHookRenderer;
import slimeknights.tconstruct.tools.client.material.ThrownShurikenRenderer;
import slimeknights.tconstruct.tools.client.material.ThrownToolRenderer;
import slimeknights.tconstruct.tools.item.ModifierCrystalItem;
import slimeknights.tconstruct.tools.logic.DoubleJumpHandler;
import slimeknights.tconstruct.tools.logic.InteractionHandler;
import slimeknights.tconstruct.tools.modules.ranged.ammo.SmashingModule;
import slimeknights.tconstruct.tools.network.TinkerControlPacket;

import javax.annotation.Nullable;

import static slimeknights.tconstruct.TConstruct.getResource;

@SuppressWarnings("unused")
@EventBusSubscriber(modid = TConstruct.MOD_ID, value = Dist.CLIENT)
public class ToolClientEvents extends ClientEventBase {
  /** Key mapping category for Tinkers, translated using {@code key.category.tconstruct.tconstruct} */
  private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(getResource("tconstruct"));
  /**
   * Keybinding for interacting using a helmet. Constructed lazily inside {@link #registerKeyBinding} rather than in a
   * static initializer: building a KeyMapping touches {@code KeyMapping}/{@code InputConstants}, so doing it at field
   * init forced those classes to initialize the moment this client-only subscriber was class-loaded during mod setup.
   * If another mod (e.g. via Sinytra Connector) has already broken {@code KeyMapping}'s static init, that early touch
   * makes Tinkers the apparent trigger of an unrelated crash. Deferring to {@link RegisterKeyMappingsEvent} avoids it.
   */
  private static KeyMapping HELMET_INTERACT;
  /** Keybinding for interacting using leggings. Initialized lazily; see {@link #HELMET_INTERACT}. */
  private static KeyMapping LEGGINGS_INTERACT;

  /** Listener to clear modifier cache */
  private static final ISafeManagerReloadListener MODIFIER_RELOAD_LISTENER = manager -> {
    ModifierManager.INSTANCE.getAllValues().forEach(modifier -> modifier.clearCache(PackType.CLIENT_RESOURCES));
  };

  @SubscribeEvent
  static void addResourceListener(AddClientReloadListenersEvent manager) {
    ModifierModelManager.init(manager);
    manager.addListener(getResource("modifier_model_maps"), ModifierModelMapManager.INSTANCE);
    MaterialTooltipCache.init(manager);
    DynamicTextureLoader.init(manager);
    manager.addListener(getResource("modifier_cache"), MODIFIER_RELOAD_LISTENER);
    manager.addListener(getResource("slimeskull_armor_models"), SlimeskullArmorModel.RELOAD_LISTENER);
    manager.addListener(getResource("harvest_tiers"), HarvestTiers.RELOAD_LISTENER);
    ArmorModelManager.init(manager);
    manager.addListener(getResource("trim_armor_texture_cache"), TrimArmorTextureSupplier.CACHE_INVALIDATOR);
  }

  @SubscribeEvent
  static void registerSpriteSources(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.SPRITE_SOURCE_TYPE);
    if (event == null) return;
    ShieldBannerModifierSpriteSource.register(event);
  }

  @SubscribeEvent
  static void registerModelLoaders(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, NeoForgeClientRegistries.Keys.UNBAKED_MODEL_LOADER);
    if (event == null) return;
    event.register(getResource("material"), MaterialModel.LOADER);
    event.register(getResource("tool"), ToolModel.LOADER);
    event.register(getResource("material_block"), MaterialBlockModel.LOADER);
  }

  @SubscribeEvent
  static void registerItemModels(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.ITEM_MODEL_TYPE);
    if (event == null) return;
    // tconstruct:fluid_container is registered by FluidClientEvents
    event.register(ToolModel.Unbaked.ID, ToolModel.Unbaked.MAP_CODEC);
    event.register(MaterialModel.Unbaked.ID, MaterialModel.Unbaked.MAP_CODEC);
    event.register(MaterialBlockModel.ID, MaterialBlockModel.ITEM_MODEL);
    event.register(TankModel.ITEM_ID, TankModel.ITEM_MODEL);
    event.register(FluidTextureModel.ID, FluidTextureModel.ITEM_MODEL);
    event.register(UniqueGuiModel.Unbaked.ID, UniqueGuiModel.Unbaked.MAP_CODEC);
  }

  @SubscribeEvent
  static void registerBlockStateModels(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, NeoForgeClientRegistries.Keys.BLOCK_STATE_MODEL_TYPE);
    if (event == null) return;
    event.registerModel(MaterialBlockModel.ID, MaterialBlockModel.BLOCK_STATE_MODEL);
    event.registerModel(TankModel.BLOCK_STATE_ID, TankModel.BLOCK_STATE_MODEL);
    event.registerModel(FluidTextureModel.ID, FluidTextureModel.BLOCK_STATE_MODEL);
  }

  @SubscribeEvent
  static void registerConditionalProperties(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.CONDITIONAL_ITEM_MODEL_PROPERTY_TYPE);
    if (event == null) return;
    TinkerItemProperties.registerConditionalProperties(event);
  }

  @SubscribeEvent
  static void registerRangeProperties(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE);
    if (event == null) return;
    TinkerItemProperties.registerRangeProperties(event);
  }

  @SubscribeEvent
  static void registerTintSources(RegisterEvent registerEvent) {
    var event = ClientRegistration.byId(registerEvent, ClientRegistries.ITEM_TINT_SOURCE_TYPE);
    if (event == null) return;
    event.register(ModifierCrystalTint.ID, ModifierCrystalTint.MAP_CODEC);
  }

  @SubscribeEvent
  static void registerClientExtensions(RegisterClientExtensionsEvent event) {
    // Item#initializeClient is gone, so every item opting into client extensions is registered here (hand transforms, crossbow poses, armor models)
    for (Item item : BuiltInRegistries.ITEM) {
      if (item instanceof IClientExtensionItem extensionItem) {
        extensionItem.initializeClient(extensions -> event.registerItem(extensions, item));
      }
    }
  }

  @SubscribeEvent
  static void registerModifierModels(ModifierModelRegistrationEvent event) {
    event.registerModel(getResource("normal"), NormalModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("overslime"), OverslimeModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("fluid"), FluidModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("tank"), TankModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("material"), MaterialModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("dyed"), DyedModifierModel.UNBAKED_INSTANCE);
    // trim shows up as valid on every tool, skip to reduce memory overhead on tools using the new system - add it using the new system if you want it
    event.registerModel(getResource("trim"), TrimModifierModel.UNBAKED_INSTANCE);
    ModifierModelMapManager.legacyBlacklist(TrimModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("potion"), PotionModifierModel.UNBAKED_INSTANCE);
    event.registerModel(getResource("smashing_fluid"), new FluidModifierModel.Unbaked(SmashingModule.TANK_HELPER));
  }

  @SubscribeEvent
  static void registerRenderers(RegisterEvent registerEvent) {
    var event = ClientRegistration.renderers(registerEvent);
    if (event == null) return;
    event.registerEntityRenderer(TinkerTools.indestructibleItem.get(), ItemEntityRenderer::new);
    event.registerEntityRenderer(TinkerTools.crystalshotEntity.get(), CrystalshotRenderer::new);
    event.registerEntityRenderer(TinkerTools.fishingHook.get(), CombatFishingHookRenderer::new);
    // TODO: config option for vanilla style renderer?
    event.registerEntityRenderer(TinkerTools.materialArrow.get(), ThrownToolRenderer::new);
    event.registerEntityRenderer(TinkerTools.thrownShuriken.get(), ThrownShurikenRenderer::new);
    event.registerEntityRenderer(TinkerTools.thrownTool.get(), ThrownToolRenderer::new);
    event.registerEntityRenderer(TinkerModifiers.fluidSpitEntity.get(), FluidEffectProjectileRenderer::new);
    event.registerEntityRenderer(TinkerModifiers.fireball.get(), context -> new ThrownItemRenderer<>(context, 0.75f, true));
  }

  @SubscribeEvent
  static void registerKeyBinding(RegisterKeyMappingsEvent event) {
    // construct the keybinds here (not in static fields) so class-loading this subscriber never forces KeyMapping init
    HELMET_INTERACT = new KeyMapping(TConstruct.makeTranslationKey("key", "helmet_interact"), KeyConflictContext.IN_GAME, InputConstants.getKey("key.keyboard.z"), CATEGORY);
    LEGGINGS_INTERACT = new KeyMapping(TConstruct.makeTranslationKey("key", "leggings_interact"), KeyConflictContext.IN_GAME, InputConstants.getKey("key.keyboard.i"), CATEGORY);
    event.registerCategory(CATEGORY);
    event.register(HELMET_INTERACT);
    event.register(LEGGINGS_INTERACT);
  }

  @SubscribeEvent
  static void registerScreens(RegisterEvent registerEvent) {
    var event = ClientRegistration.screens(registerEvent);
    if (event == null) return;
    event.register(TinkerTools.toolContainer.get(), ToolContainerScreen::new);
  }

  @SubscribeEvent
  static void clientSetupEvent(FMLClientSetupEvent event) {
    NeoForge.EVENT_BUS.addListener(ToolClientEvents::handleKeyBindings);
    NeoForge.EVENT_BUS.addListener(ToolClientEvents::handleInput);
    AbstractArmorModel.init();

    event.enqueueWork(() -> {
      // fake ingot showing in the book is a little nicer than the repair kits
      AbstractMaterialContent.registerFallbackPart(TinkerToolParts.fakeIngot);
      AbstractMaterialContent.registerFallbackPart(TinkerToolParts.fakeStorageBlockItem);
      // item properties are registered by ID in registerConditionalProperties and registerRangeProperties, the client item JSON selects them per item
    });
  }

  @SubscribeEvent
  static void registerParticleFactories(RegisterEvent registerEvent) {
    var event = ClientRegistration.particles(registerEvent);
    if (event == null) return;
    ParticleResources.SpriteParticleRegistration<SimpleParticleType> factory = AttackParticle.Factory::new;
    event.registerSpriteSet(TinkerTools.hammerAttackParticle.get(), factory);
    event.registerSpriteSet(TinkerTools.axeAttackParticle.get(), factory);
    event.registerSpriteSet(TinkerTools.bonkAttackParticle.get(), factory);
  }

  /**
   * Tint source for the modifier crystal, using the modifier color. Used in client item JSON as {@code {"type": "tconstruct:modifier_crystal"}}.
   * Tool and armor tints are handled inside {@link ToolModel}, as their tints depend on the modifier models.
   */
  public record ModifierCrystalTint() implements ItemTintSource {
    public static final Identifier ID = getResource("modifier_crystal");
    public static final ModifierCrystalTint INSTANCE = new ModifierCrystalTint();
    public static final MapCodec<ModifierCrystalTint> MAP_CODEC = MapCodec.unit(INSTANCE);

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
      ModifierId modifier = ModifierCrystalItem.getModifier(stack);
      if (modifier != null) {
        // item colors honor the alpha byte; ResourceColorManager returns 0xRRGGBB (alpha 0),
        // which renders the tinted layer0 fully transparent (the crystal looked invisible). Force opaque.
        return 0xFF000000 | ResourceColorManager.getColor(Util.makeTranslationKey("modifier", modifier));
      }
      return -1;
    }

    @Override
    public MapCodec<ModifierCrystalTint> type() {
      return MAP_CODEC;
    }
  }

  // values to check if a key was being pressed last tick, safe as a static value as we only care about a single player client side
  /** If true, we were jumping last tick */
  private static boolean wasJumping = false;
  /** If true, we were interacting with helmet last tick */
  private static boolean wasHelmetInteracting = false;
  /** If true, we were interacting with leggings last tick */
  private static boolean wasLeggingsInteracting = false;

  /** Called on player tick to handle keybinding presses */
  private static void handleKeyBindings(PlayerTickEvent.Pre event) {
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft.player != null && minecraft.player == event.getEntity() && !minecraft.player.isSpectator()) {

      // jumping in mid air for double jump
      // ensure we pressed the key since the last tick, holding should not use all your jumps at once
      boolean isJumping = minecraft.options.keyJump.isDown();
      if (!wasJumping && isJumping) {
        if (TinkerEffects.antigravity.get().antigravityJump(event.getEntity())) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.ANTIGRAVITY_JUMP);
        }
        else if (DoubleJumpHandler.extraJump(event.getEntity())) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.DOUBLE_JUMP);
        }
      }
      wasJumping = isJumping;

      // helmet interaction (keybinds are lazily constructed in registerKeyBinding; guard in case input fires first)
      boolean isHelmetInteracting = HELMET_INTERACT != null && HELMET_INTERACT.isDown();
      if (!wasHelmetInteracting && isHelmetInteracting) {
        TooltipKey key = SafeClientAccess.getTooltipKey();
        if (InteractionHandler.startArmorInteract(event.getEntity(), EquipmentSlot.HEAD, key)) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.getStartHelmetInteract(key));
        }
      }
      if (wasHelmetInteracting && !isHelmetInteracting) {
        if (InteractionHandler.stopArmorInteract(event.getEntity(), EquipmentSlot.HEAD)) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.STOP_HELMET_INTERACT);
        }
      }

      // leggings interaction
      boolean isLeggingsInteract = LEGGINGS_INTERACT != null && LEGGINGS_INTERACT.isDown();
      if (!wasLeggingsInteracting && isLeggingsInteract) {
        TooltipKey key = SafeClientAccess.getTooltipKey();
        if (InteractionHandler.startArmorInteract(event.getEntity(), EquipmentSlot.LEGS, key)) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.getStartLeggingsInteract(key));
        }
      }
      if (wasLeggingsInteracting && !isLeggingsInteract) {
        if (InteractionHandler.stopArmorInteract(event.getEntity(), EquipmentSlot.LEGS)) {
          TinkerNetwork.getInstance().sendToServer(TinkerControlPacket.STOP_LEGGINGS_INTERACT);
        }
      }

      wasHelmetInteracting = isHelmetInteracting;
      wasLeggingsInteracting = isLeggingsInteract;
    }
  }

  @SuppressWarnings("removal")
  private static void handleInput(MovementInputUpdateEvent event) {
    Player player = event.getEntity();
    if (player.isUsingItem() && !player.isPassenger()) {
      ItemStack using = player.getUseItem();
      // start with the attribute
      double speed = player.getAttributeValue(TinkerAttributes.USE_ITEM_SPEED);
      // start by calculating tool stat, not an attribute to ensure both hands get their say
      if (using.is(TinkerTags.Items.HELD)) {
        ToolStack tool = ToolStack.from(using);
        speed += tool.getStats().get(ToolStats.USE_ITEM_SPEED) - ToolStats.USE_ITEM_SPEED.getDefaultValue();
      }
      // next, add in deprecated key bonus
      speed = Math.clamp(speed + ArmorStatModule.getStat(player, TinkerDataKeys.USE_ITEM_SPEED), 0, 1);
      // update speed, note if the armor stat is 0 and the held tool is not tinkers this is a no-op effectively
      // multiply by 5 to cancel out the vanilla 20% (the default use effects speed multiplier, applied by the player after this event)
      ClientInput input = event.getInput();
      input.moveVector = input.getMoveVector().scale((float) (speed * 5));
    }
  }
}
