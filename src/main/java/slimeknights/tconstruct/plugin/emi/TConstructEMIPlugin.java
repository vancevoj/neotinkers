package slimeknights.tconstruct.plugin.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.stack.EmiStackInteraction;
import net.minecraft.client.renderer.Rect2i;
import slimeknights.mantle.client.screen.MultiModuleScreen;
import slimeknights.tconstruct.smeltery.client.screen.IScreenWithFluidTank;
import slimeknights.tconstruct.smeltery.client.screen.IScreenWithFluidTank.FluidLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidType;
import slimeknights.mantle.recipe.helper.RecipeHelper;
import slimeknights.mantle.registration.object.FluidObject;
import slimeknights.mantle.recipe.crafting.ShapedRetexturedRecipe;
import slimeknights.mantle.util.RetexturedHelper;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.common.config.Config;
import slimeknights.tconstruct.fluids.TinkerFluids;
import slimeknights.tconstruct.fluids.fluids.PotionFluidType;
import slimeknights.tconstruct.library.materials.definition.MaterialId;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.recipe.TinkerRecipeTypes;
import slimeknights.tconstruct.library.recipe.alloying.AlloyRecipe;
import slimeknights.tconstruct.library.recipe.casting.ICastingRecipe;
import slimeknights.tconstruct.library.recipe.casting.IDisplayableCastingRecipe;
import slimeknights.tconstruct.library.recipe.casting.material.MaterialCastingLookup;
import slimeknights.tconstruct.library.recipe.display.FilteredRecipe;
import slimeknights.tconstruct.library.recipe.display.VanillaFilteredRecipe;
import slimeknights.tconstruct.library.recipe.entitymelting.EntityMeltingRecipe;
import slimeknights.tconstruct.library.recipe.fuel.MeltingFuel;
import slimeknights.tconstruct.library.recipe.material.IDisplayMaterialRecipe;
import slimeknights.tconstruct.library.recipe.material.MaterialRecipeCache;
import slimeknights.tconstruct.library.recipe.material.MaterialsCraftingTableRecipe;
import slimeknights.tconstruct.library.recipe.material.ShapedMaterialRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.adding.OverslimeCraftingTableRecipe;
import slimeknights.tconstruct.library.recipe.melting.IDisplayableMeltingRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.adding.IDisplayModifierRecipe;
import slimeknights.tconstruct.library.recipe.modifiers.severing.SeveringRecipe;
import slimeknights.tconstruct.library.recipe.molding.MoldingRecipe;
import slimeknights.tconstruct.library.recipe.partbuilder.IDisplayPartBuilderRecipe;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayCraftingTinkering;
import slimeknights.tconstruct.library.recipe.tinkerstation.IDisplayToolTinkering;
import slimeknights.tconstruct.library.recipe.tinkerstation.building.ToolBuildingRecipe;
import slimeknights.tconstruct.library.recipe.worktable.IModifierWorktableRecipe;
import slimeknights.tconstruct.library.tools.SlotType;
import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.recipe.modifiers.ModifierRecipeLookup;
import slimeknights.tconstruct.library.tools.definition.module.build.ToolTraitHook;
import slimeknights.tconstruct.library.tools.helper.ToolBuildHandler;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.item.IModifiableDisplay;
import slimeknights.tconstruct.library.tools.layout.StationSlotLayoutLoader;
import slimeknights.tconstruct.library.tools.nbt.MaterialIdNBT;
import slimeknights.tconstruct.library.tools.nbt.MaterialNBT;
import slimeknights.tconstruct.library.tools.nbt.ModifierNBT;
import slimeknights.tconstruct.library.tools.part.IMaterialItem;
import slimeknights.tconstruct.plugin.emi.TConstructEmiHelper.Display;
import slimeknights.tconstruct.plugin.jei.entity.DefaultEntityMeltingRecipe;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.data.SmelteryCompat;
import slimeknights.tconstruct.smeltery.item.CopperCanItem;
import slimeknights.tconstruct.smeltery.item.TankItem;
import slimeknights.tconstruct.smeltery.block.component.SearedTankBlock.TankType;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tools.TinkerTools;
import slimeknights.tconstruct.tables.recipe.CraftingTableRepairKitRecipe;
import slimeknights.tconstruct.tables.recipe.TinkerStationRepairRecipe;
import slimeknights.tconstruct.tools.item.CreativeSlotItem;
import slimeknights.tconstruct.tools.item.ModifierCrystalItem;
import slimeknights.tconstruct.tools.TinkerModifiers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * EMI integration for Neo Tinkers'. A native EMI plugin (EMI uses it instead of the JEI plugin when both are installed),
 * so it mirrors {@link slimeknights.tconstruct.plugin.jei.JEIPlugin}: the same categories, recipe lists, workstations and
 * item subtypes. It must not touch JEI classes, as EMI can be installed without JEI.
 */
@EmiEntrypoint
public class TConstructEMIPlugin implements EmiPlugin {
  /** Recipes that are meant as jokes and tend to confuse players, so are hidden, same as JEI */
  private static final ResourceLocation[] EASTER_EGG_RECIPES = {
    TConstruct.getResource("tables/tinkers_forge"),
    TConstruct.getResource("tables/scorched_forge"),
    TConstruct.getResource("tables/seared_forge_material"),
    TConstruct.getResource("tables/scorched_forge_material")
  };

  @Override
  public void register(EmiRegistry registry) {
    EmiSlotRenderer.clearCache();
    EmiEntityRenderer.clearCache();
    MaterialEmiRecipe.clearCache();
    MaterialEmiStack.clearCache();
    AbstractTinkerStationEmiRecipe.clearLookupCache();
    RecipeManager manager = registry.getRecipeManager();
    Level level = Minecraft.getInstance().level;
    if (manager == null || level == null) {
      return;
    }
    RegistryAccess access = level.registryAccess();

    registry.addIngredientSerializer(ModifierEmiStack.class, ModifierEmiStack.Serializer.INSTANCE);
    registry.addIngredientSerializer(SlotEmiStack.class, SlotEmiStack.Serializer.INSTANCE);
    registry.addIngredientSerializer(MaterialEmiStack.class, MaterialEmiStack.Serializer.INSTANCE);
    registry.addIngredientSerializer(PatternEmiStack.class, PatternEmiStack.Serializer.INSTANCE);
    registerCategories(registry, manager);
    registerComparisons(registry);
    registerStacks(registry);

    // crafting station: EMI "+" transfer of crafting recipes into its grid
    registry.addRecipeHandler(TinkerTables.craftingStationContainer.get(), new CraftingStationRecipeHandler());
    // tinker station and anvils: modifier and tool building recipes fill the inputs, as the JEI transfer
    registry.addRecipeHandler(TinkerTables.tinkerStationContainer.get(), new TinkerStationRecipeHandler());
    // tool inventories with a crafting grid, as the JEI transfer
    registry.addRecipeHandler(TinkerTools.toolContainer.get(), new ToolInventoryRecipeHandler());

    // screens: side panels such as the chest next to a station stay clear of the index (Mantle's JEI extra areas),
    // and fluids in tanks can be looked up (the JEI tank handler)
    // multi-module screens only use their main bounds while rendering and include the side panels otherwise, so EMI
    // laid out the index differently when handling a key or click and lost the hovered stack in the tinker station
    registry.addGenericScreenBoundsProvider(screen -> {
      if (screen instanceof MultiModuleScreen<?> modules && modules.realWidth > 0 && modules.realHeight > 0) {
        return new Bounds(modules.cornerX, modules.cornerY, modules.realWidth, modules.realHeight);
      }
      return Bounds.EMPTY;
    });
    registry.addGenericExclusionArea((screen, consumer) -> {
      if (screen instanceof MultiModuleScreen<?> modules) {
        for (Rect2i area : modules.getModuleAreas()) {
          consumer.accept(new Bounds(area.getX(), area.getY(), area.getWidth(), area.getHeight()));
        }
      }
    });
    registry.addGenericStackProvider((screen, x, y) -> {
      if (screen instanceof IScreenWithFluidTank tanks) {
        FluidLocation fluid = tanks.getFluidUnderMouse(x, y);
        if (fluid != null && !fluid.fluid().isEmpty()) {
          return new EmiStackInteraction(TConstructEmiHelper.fluid(fluid.fluid()), null, false);
        }
      }
      return EmiStackInteraction.EMPTY;
    });

    // fuels first, the melting recipes need them
    List<MeltingFuel> fuels = RecipeHelper.getRecipes(manager, TinkerRecipeTypes.FUEL.get(), MeltingFuel.class);
    EmiFuels.setFuels(fuels);
    // in temperature order, as JEI sorts them
    TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.FUEL.get(), MeltingFuel.class, null).stream()
      .sorted(Comparator.comparingInt(fuel -> fuel.recipe().getTemperature()))
      .forEach(fuel -> registry.addRecipe(new FuelEmiRecipe(fuel.id(), fuel.recipe())));

    // casting, every recipe JEI shows without a focus
    addCasting(registry, access, manager, TinkerRecipeTypes.CASTING_BASIN.get(), TConstructEmiCategories.CASTING_BASIN, true);
    addCasting(registry, access, manager, TinkerRecipeTypes.CASTING_TABLE.get(), TConstructEmiCategories.CASTING_TABLE, false);

    // molding
    for (Display<MoldingRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.MOLDING_TABLE.get(), MoldingRecipe.class, null)) {
      registry.addRecipe(new MoldingEmiRecipe(display.id(), display.recipe()));
    }
    for (Display<MoldingRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.MOLDING_BASIN.get(), MoldingRecipe.class, null)) {
      registry.addRecipe(new MoldingEmiRecipe(display.id(), display.recipe()));
    }

    // melting and foundry share recipes, foundry uses its own IDs so they stay unique
    for (Display<IDisplayableMeltingRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.MELTING.get(), IDisplayableMeltingRecipe.class, null)) {
      MeltingEmiRecipe.create(TConstructEmiCategories.MELTING, display.id(), display.recipe()).forEach(registry::addRecipe);
    }
    for (Display<IDisplayableMeltingRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.MELTING.get(), IDisplayableMeltingRecipe.class, "foundry")) {
      FoundryEmiRecipe.create(TConstructEmiCategories.FOUNDRY, display.id(), display.recipe()).forEach(registry::addRecipe);
    }

    // entity melting, plus the default recipe for every other entity
    List<Display<EntityMeltingRecipe>> entityMelting = TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.ENTITY_MELTING.get(), EntityMeltingRecipe.class, null);
    for (Display<EntityMeltingRecipe> display : entityMelting) {
      registry.addRecipe(new EntityMeltingEmiRecipe(display.id(), display.recipe()));
    }
    DefaultEntityMeltingRecipe defaultMelting = new DefaultEntityMeltingRecipe(entityMelting.stream().map(Display::recipe).toList());
    registry.addRecipe(new EntityMeltingEmiRecipe(TConstruct.getResource("/entity_melting/default"), defaultMelting));

    // alloying
    for (Display<AlloyRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.ALLOYING.get(), AlloyRecipe.class, null)) {
      registry.addRecipe(new AlloyEmiRecipe(display.id(), display.recipe()));
    }

    // modifiers, sorted by slot type like JEI
    TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.TINKER_STATION.get(), IDisplayModifierRecipe.class, null).stream()
      .sorted(Comparator.comparing(display -> {
        SlotType type = display.recipe().getSlotType();
        return type == null ? "zzzzzzzzzz" : type.getName();
      }))
      .forEach(display -> registry.addRecipe(new ModifierEmiRecipe(display.id(), display.recipe())));

    // tool tinkering, recipes JEI only shows for a focus are left out as EMI has no focus filtering
    for (Display<IDisplayToolTinkering> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.TINKER_STATION.get(), IDisplayToolTinkering.class, "tool_tinkering")) {
      if (display.recipe().showUnfocused()) {
        ToolTinkeringEmiRecipe.create(display.id(), display.recipe()).forEach(registry::addRecipe);
      }
    }

    // severing
    for (Display<SeveringRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.SEVERING.get(), SeveringRecipe.class, null)) {
      registry.addRecipe(new SeveringEmiRecipe(display.id(), display.recipe()));
    }

    // tool building, in the tinker station order
    TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.TINKER_STATION.get(), ToolBuildingRecipe.class, null).stream()
      .sorted(Comparator.comparingInt(display -> StationSlotLayoutLoader.getInstance().get(display.recipe().getLayoutSlotId()).getSortIndex()))
      .forEach(display -> registry.addRecipe(new ToolBuildingEmiRecipe(display.id(), display.recipe())));

    // materials
    List<IDisplayMaterialRecipe> materials = Stream.<IDisplayMaterialRecipe>concat(
        MaterialRecipeCache.getSortedRecipes().stream(),
        Stream.concat(MaterialCastingLookup.getSortedCastingFluids().stream(), MaterialCastingLookup.getSortedCompositeFluids().stream()))
      .sorted(Comparator.comparing(IDisplayMaterialRecipe::getMaterial)).toList();
    for (int i = 0; i < materials.size(); i++) {
      IDisplayMaterialRecipe material = materials.get(i);
      ResourceLocation id = Objects.requireNonNullElseGet(material.getRecipeId(), () -> TConstruct.getResource("material"));
      registry.addRecipe(new MaterialEmiRecipe(TConstructEmiHelper.syntheticId("materials", id, i), material));
    }

    // part builder
    for (Display<IDisplayPartBuilderRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.PART_BUILDER.get(), IDisplayPartBuilderRecipe.class, "part_builder")) {
      PartBuilderEmiRecipe.create(display.id(), display.recipe()).forEach(registry::addRecipe);
    }

    // modifier worktable, hiding recipes without valid modifiers like JEI
    for (Display<IModifierWorktableRecipe> display : TConstructEmiHelper.getDisplays(access, manager, TinkerRecipeTypes.MODIFIER_WORKTABLE.get(), IModifierWorktableRecipe.class, "modifier_worktable")) {
      if (!display.recipe().getModifierOptions(null).isEmpty()) {
        registry.addRecipe(new ModifierWorktableEmiRecipe(display.id(), display.recipe()));
      }
    }

    // tool tinkering in the crafting table, such as repairing with a repair kit
    addCraftingTinkering(registry, access, manager);

    // crafting recipes whose result follows the inputs, replacing EMI's display with a plain result
    addMaterialCrafting(registry, access, manager);

    // hide the joke recipes
    for (ResourceLocation id : EASTER_EGG_RECIPES) {
      registry.removeRecipes(id);
    }
  }

  /** Adds the casting recipes of a type */
  private static void addCasting(EmiRegistry registry, RegistryAccess access, RecipeManager manager, RecipeType<ICastingRecipe> type, EmiRecipeCategory category, boolean basin) {
    for (Display<IDisplayableCastingRecipe> display : TConstructEmiHelper.getDisplays(access, manager, type, IDisplayableCastingRecipe.class, null)) {
      if (display.recipe().showUnfocused()) {
        CastingEmiRecipe.create(category, display.id(), display.recipe(), basin).forEach(registry::addRecipe);
      }
    }
  }

  /** Adds the crafting table displays for tool tinkering, same recipes the JEI plugin adds to the crafting category */
  private static void addCraftingTinkering(EmiRegistry registry, RegistryAccess access, RecipeManager manager) {
    List<IDisplayCraftingTinkering> recipes = new ArrayList<>(VanillaFilteredRecipe.getRecipes(access, manager, RecipeType.CRAFTING, IDisplayCraftingTinkering.class));
    RecipeHolder<CraftingRecipe> craftingRepair = manager.getAllRecipesFor(RecipeType.CRAFTING).stream().filter(holder -> holder.value() instanceof CraftingTableRepairKitRecipe).findFirst().orElse(null);
    TinkerStationRepairRecipe tinkerRepair = manager.getAllRecipesFor(TinkerRecipeTypes.TINKER_STATION.get()).stream()
      .map(RecipeHolder::value).filter(recipe -> recipe instanceof TinkerStationRepairRecipe).map(recipe -> (TinkerStationRepairRecipe) recipe).findFirst().orElse(null);
    if (craftingRepair != null && tinkerRepair != null) {
      List<IDisplayCraftingTinkering> repairs = tinkerRepair.getRecipes(access);
      TinkerStationRepairRecipe.setCraftingId(repairs, craftingRepair.id());
      recipes.addAll(repairs);
    }
    for (int i = 0; i < recipes.size(); i++) {
      IDisplayCraftingTinkering recipe = recipes.get(i);
      if (recipe.showUnfocused()) {
        registry.addRecipe(new CraftingTinkeringEmiRecipe(TConstructEmiHelper.syntheticId("crafting_tinkering", recipe.getId(), i), recipe));
      }
    }
  }

  /** Replaces EMI's display of Tinkers' material, overslime and Mantle's retextured crafting recipes, same as the JEI crafting extensions */
  @SuppressWarnings({"unchecked", "rawtypes"})
  private static void addMaterialCrafting(EmiRegistry registry, RegistryAccess access, RecipeManager manager) {
    List<ResourceLocation> easterEggs = List.of(EASTER_EGG_RECIPES);
    for (RecipeHolder<CraftingRecipe> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
      if (easterEggs.contains(holder.id())) {
        continue;
      }
      CraftingRecipe recipe = holder.value();
      MaterialCraftingEmiRecipe display = null;
      try {
        if (recipe instanceof ShapedRetexturedRecipe) {
          // Mantle has no EMI plugin, so its retextured recipes are shown here for every mod using them
          display = MaterialCraftingEmiRecipe.retextured((RecipeHolder) holder, access);
        } else if (recipe instanceof ShapedMaterialRecipe) {
          display = MaterialCraftingEmiRecipe.material((RecipeHolder) holder, recipe.getResultItem(access));
        } else if (recipe instanceof MaterialsCraftingTableRecipe) {
          display = MaterialCraftingEmiRecipe.materials((RecipeHolder) holder, recipe.getResultItem(access));
          // a part with no items (such as compat metals without the compat mod) is hidden, as JEI shows nothing for it
          if (display == null) {
            registry.removeRecipes(holder.id());
          }
        } else if (recipe instanceof OverslimeCraftingTableRecipe) {
          display = MaterialCraftingEmiRecipe.overslime((RecipeHolder) holder);
        }
      } catch (RuntimeException e) {
        TConstruct.LOG.error("Failed to create EMI crafting display for {}", holder.id(), e);
      }
      if (display != null) {
        registry.removeRecipes(holder.id());
        registry.addRecipe(display);
      }
    }
  }

  /** Adds the categories with their workstations, same as the JEI catalysts */
  private static void registerCategories(EmiRegistry registry, RecipeManager manager) {
    for (EmiRecipeCategory category : List.of(
      TConstructEmiCategories.CASTING_BASIN, TConstructEmiCategories.CASTING_TABLE, TConstructEmiCategories.MOLDING,
      TConstructEmiCategories.MELTING, TConstructEmiCategories.ALLOY, TConstructEmiCategories.ENTITY_MELTING,
      TConstructEmiCategories.FOUNDRY, TConstructEmiCategories.FUEL,
      TConstructEmiCategories.MODIFIERS, TConstructEmiCategories.SEVERING, TConstructEmiCategories.TOOL_BUILDING,
      TConstructEmiCategories.TOOL_TINKERING, TConstructEmiCategories.MATERIALS, TConstructEmiCategories.PART_BUILDER,
      TConstructEmiCategories.MODIFIER_WORKTABLE)) {
      registry.addCategory(category);
    }

    // tables, with their texture variants
    addTable(registry, TinkerTables.craftingStation, ItemTags.LOGS, true, VanillaEmiRecipeCategories.CRAFTING);
    addTable(registry, TinkerTables.partBuilder, ItemTags.PLANKS, true, TConstructEmiCategories.PART_BUILDER);
    addTable(registry, TinkerTables.tinkerStation, ItemTags.PLANKS, true, TConstructEmiCategories.MODIFIERS, TConstructEmiCategories.TOOL_BUILDING, TConstructEmiCategories.TOOL_TINKERING);
    addTable(registry, TinkerTables.tinkersAnvil, TinkerTags.Items.ANVIL_METAL, false, TConstructEmiCategories.MODIFIERS, TConstructEmiCategories.TOOL_BUILDING, TConstructEmiCategories.TOOL_TINKERING);
    addTable(registry, TinkerTables.scorchedAnvil, TinkerTags.Items.ANVIL_METAL, false, TConstructEmiCategories.MODIFIERS, TConstructEmiCategories.TOOL_BUILDING, TConstructEmiCategories.TOOL_TINKERING);
    addTable(registry, TinkerTables.modifierWorktable, TinkerTags.Items.WORKSTATION_ROCK, true, TConstructEmiCategories.MODIFIER_WORKTABLE);

    // smeltery
    addWorkstation(registry, EmiStack.of(TinkerSmeltery.searedMelter), TConstructEmiCategories.MELTING, TConstructEmiCategories.FUEL);
    addWorkstation(registry, EmiStack.of(TinkerSmeltery.searedHeater), VanillaEmiRecipeCategories.FUEL, TConstructEmiCategories.FUEL);
    addCasting(registry, manager, TinkerSmeltery.searedTable, TConstructEmiCategories.CASTING_TABLE, TinkerRecipeTypes.MOLDING_TABLE.get());
    addCasting(registry, manager, TinkerSmeltery.searedBasin, TConstructEmiCategories.CASTING_BASIN, TinkerRecipeTypes.MOLDING_BASIN.get());
    addTable(registry, TinkerSmeltery.smelteryController, TinkerTags.Items.SMELTERY_BRICKS, false, TConstructEmiCategories.MELTING, TConstructEmiCategories.ALLOY, TConstructEmiCategories.ENTITY_MELTING, TConstructEmiCategories.FUEL);

    // foundry
    addWorkstation(registry, EmiStack.of(TinkerSmeltery.scorchedAlloyer), TConstructEmiCategories.ALLOY, TConstructEmiCategories.FUEL);
    addCasting(registry, manager, TinkerSmeltery.scorchedTable, TConstructEmiCategories.CASTING_TABLE, TinkerRecipeTypes.MOLDING_TABLE.get());
    addCasting(registry, manager, TinkerSmeltery.scorchedBasin, TConstructEmiCategories.CASTING_BASIN, TinkerRecipeTypes.MOLDING_BASIN.get());
    addTable(registry, TinkerSmeltery.foundryController, TinkerTags.Items.FOUNDRY_BRICKS, false, TConstructEmiCategories.FOUNDRY, TConstructEmiCategories.FUEL);

    // modifiers that do the job of a workstation
    addModifierWorkstation(registry, TinkerTags.Modifiers.CRAFTING, VanillaEmiRecipeCategories.CRAFTING);
    addModifierWorkstation(registry, TinkerTags.Modifiers.SMELTING, VanillaEmiRecipeCategories.SMELTING);
    addModifierWorkstation(registry, TinkerTags.Modifiers.SEVERING, TConstructEmiCategories.SEVERING);
    addModifierWorkstation(registry, TinkerTags.Modifiers.MELTING, TConstructEmiCategories.MELTING, TConstructEmiCategories.ENTITY_MELTING);

    // tools whose traits do the job of a workstation
    for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TinkerTags.Items.MODIFIABLE)) {
      if (item.value() instanceof IModifiableDisplay modifiable) {
        ModifierNBT traits = ToolTraitHook.getTraits(modifiable.getToolDefinition(), MaterialNBT.EMPTY);
        EmiStack tool = EmiStack.of(modifiable.getRenderTool());
        if (traits.has(TinkerTags.Modifiers.CRAFTING)) {
          registry.addWorkstation(VanillaEmiRecipeCategories.CRAFTING, tool);
        }
        if (traits.has(TinkerTags.Modifiers.SMELTING)) {
          registry.addWorkstation(VanillaEmiRecipeCategories.SMELTING, tool);
        }
        if (traits.has(TinkerTags.Modifiers.SEVERING)) {
          registry.addWorkstation(TConstructEmiCategories.SEVERING, tool);
        }
        if (traits.has(TinkerTags.Modifiers.MELTING)) {
          registry.addWorkstation(TConstructEmiCategories.MELTING, tool);
          // only entity melting if its melee too
          if (item.is(TinkerTags.Items.MELEE)) {
            registry.addWorkstation(TConstructEmiCategories.ENTITY_MELTING, tool);
          }
        }
      }
    }
  }

  /** Adds every modifier in the tag as a workstation, same as the JEI modifier catalysts */
  private static void addModifierWorkstation(EmiRegistry registry, TagKey<Modifier> tag, EmiRecipeCategory... categories) {
    for (Modifier modifier : ModifierManager.getTagValues(tag)) {
      addWorkstation(registry, new ModifierEmiStack(new ModifierEntry(modifier, 1)), categories);
    }
  }

  /** Adds a workstation to several categories */
  private static void addWorkstation(EmiRegistry registry, EmiIngredient stack, EmiRecipeCategory... categories) {
    for (EmiRecipeCategory category : categories) {
      registry.addWorkstation(category, stack);
    }
  }

  /** Adds a table and its texture variants as a workstation */
  private static void addTable(EmiRegistry registry, ItemLike table, TagKey<Item> tag, boolean addDefault, EmiRecipeCategory... categories) {
    List<EmiStack> variants = new ArrayList<>();
    if (addDefault) {
      variants.add(EmiStack.of(table));
    }
    RetexturedHelper.addTagVariants(stack -> {
      variants.add(EmiStack.of(stack));
      return false;
    }, table, tag);
    if (!variants.isEmpty()) {
      addWorkstation(registry, EmiIngredient.of(variants), categories);
    }
  }

  /** Adds a casting block as a workstation, and for molding if it has molding recipes */
  private static void addCasting(EmiRegistry registry, RecipeManager manager, ItemLike item, EmiRecipeCategory category, RecipeType<MoldingRecipe> molding) {
    EmiStack stack = EmiStack.of(item);
    registry.addWorkstation(category, stack);
    if (!manager.getAllRecipesFor(molding).isEmpty()) {
      registry.addWorkstation(TConstructEmiCategories.MOLDING, stack);
    }
  }

  /**
   * Item comparisons, the EMI version of the JEI subtype interpreters. Recipe lookups compare by these, so parts compare
   * by material and tanks by fluid. Like JEI's recipe lookups, multipart tools and tables ignore their materials.
   */
  private static void registerComparisons(EmiRegistry registry) {
    // parts compare by material, ignoring variants
    Comparison material = Comparison.compareData(stack -> {
      MaterialVariantId id = IMaterialItem.getMaterialFromStack(stack.getItemStack());
      return id.equals(MaterialId.UNKNOWN) ? null : id.getId();
    });
    for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TinkerTags.Items.TOOL_PARTS)) {
      registry.setDefaultComparison(item.value(), material);
    }
    // single part tools compare by their material
    Comparison firstMaterial = Comparison.compareData(stack -> {
      List<MaterialVariantId> materials = MaterialIdNBT.from(stack.getItemStack()).getMaterials();
      return materials.isEmpty() ? null : materials.get(0).getId();
    });
    for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TinkerTags.Items.SINGLEPART_TOOL)) {
      registry.setDefaultComparison(item.value(), firstMaterial);
    }
    // potions compare by their potion
    Comparison potion = Comparison.compareData(stack -> stack.getComponentChanges().get(DataComponents.POTION_CONTENTS));
    registry.setDefaultComparison(TinkerFluids.potion.asItem(), potion);
    registry.setDefaultComparison(TinkerFluids.potion.get(), potion);
    // fluid containers compare by fluid
    registry.setDefaultComparison(TinkerSmeltery.copperCan.get(), Comparison.compareData(stack -> CopperCanItem.getSubtype(stack.getItemStack())));
    Comparison tank = Comparison.compareData(stack -> TankItem.getSubtype(stack.getItemStack()));
    for (TankType type : TankType.values()) {
      registry.setDefaultComparison(TinkerSmeltery.searedTank.get(type).asItem(), tank);
      registry.setDefaultComparison(TinkerSmeltery.scorchedTank.get(type).asItem(), tank);
    }
    for (ItemLike item : List.of(TinkerSmeltery.searedLantern, TinkerSmeltery.scorchedLantern, TinkerSmeltery.searedFluidCannon, TinkerSmeltery.scorchedFluidCannon, TinkerSmeltery.endFluidCannon)) {
      registry.setDefaultComparison(item.asItem(), tank);
    }
    // slots and crystals compare by their contents
    registry.setDefaultComparison(TinkerModifiers.creativeSlotItem.get(), Comparison.compareData(stack -> {
      SlotType type = CreativeSlotItem.getSlot(stack.getItemStack());
      return type == null ? "" : type.getName();
    }));
    registry.setDefaultComparison(TinkerModifiers.modifierCrystal.get(), Comparison.compareData(stack -> Objects.toString(ModifierCrystalItem.getModifier(stack.getItemStack()), "")));
  }

  /** Index changes, same as the JEI ingredients and runtime changes */
  private static void registerStacks(EmiRegistry registry) {
    // modifiers and slot types, so clicking one shows how to get it and what uses it
    if (Config.CLIENT.showModifiersInJEI.get()) {
      for (ModifierEntry entry : ModifierRecipeLookup.getRecipeModifierList()) {
        registry.addEmiStack(new ModifierEmiStack(entry));
      }
    }
    for (SlotType type : SlotType.getAllSlotTypes()) {
      registry.addEmiStack(new SlotEmiStack(type, 1));
    }
    // modifier crystals and creative slots are shown through the modifiers and slots instead
    registry.removeEmiStacks(stack -> {
      ItemStack item = stack.getItemStack();
      return item.is(TinkerModifiers.modifierCrystal.get()) || item.is(TinkerModifiers.creativeSlotItem.get());
    });
    // EMI copies JEI's modifier and slot ingredients into its index when our JEI plugin runs next to EMI (EMI normally
    // skips it, but not in every setup). Those copies are keyed by the modifier or slot type, ours never are by a modifier,
    // so without this every modifier showed twice
    registry.removeEmiStacks(stack -> {
      Object key = stack.getKey();
      return (key instanceof Modifier && !(stack instanceof ModifierEmiStack)) || (key instanceof SlotType && !(stack instanceof SlotEmiStack));
    });

    // tool and part material filters from the client config
    String showOnlyTools = Config.CLIENT.showOnlyToolMaterial.get();
    String showOnlyParts = Config.CLIENT.showOnlyPartMaterial.get();
    if (!showOnlyTools.isEmpty() || !showOnlyParts.isEmpty()) {
      List<ItemStack> hide = new ArrayList<>();
      List<ItemStack> show = new ArrayList<>();
      if (!showOnlyTools.isEmpty()) {
        for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TinkerTags.Items.MODIFIABLE)) {
          if (item.value() instanceof IModifiable modifiable) {
            ToolBuildHandler.addVariants(hide::add, modifiable, "");
            ToolBuildHandler.addVariants(show::add, modifiable, showOnlyTools);
          }
        }
      }
      if (!showOnlyParts.isEmpty()) {
        for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TinkerTags.Items.TOOL_PARTS)) {
          if (item.value() instanceof IMaterialItem part) {
            part.addVariants(hide::add, "");
            part.addVariants(show::add, showOnlyParts);
          }
        }
      }
      hide.removeIf(stack -> show.stream().anyMatch(shown -> ItemStack.isSameItemSameComponents(stack, shown)));
      if (!hide.isEmpty()) {
        registry.removeEmiStacks(emi -> {
          ItemStack stack = emi.getItemStack();
          return !stack.isEmpty() && hide.stream().anyMatch(hidden -> ItemStack.isSameItemSameComponents(stack, hidden));
        });
      }
    }

    // table, smeltery and anvil variants, and filled tanks, when requested
    List<ItemStack> add = new ArrayList<>();
    java.util.function.Predicate<ItemStack> addVariant = stack -> {
      add.add(stack);
      return false;
    };
    if (Config.CLIENT.showAllTableVariants.get()) {
      RetexturedHelper.addTagVariants(addVariant, TinkerTables.craftingStation, ItemTags.LOGS);
      RetexturedHelper.addTagVariants(addVariant, TinkerTables.partBuilder, ItemTags.PLANKS);
      RetexturedHelper.addTagVariants(addVariant, TinkerTables.tinkerStation, ItemTags.PLANKS);
      RetexturedHelper.addTagVariants(addVariant, TinkerTables.modifierWorktable, TinkerTags.Items.WORKSTATION_ROCK);
    }
    if (Config.CLIENT.showAllSmelteryVariants.get()) {
      for (ItemLike block : List.of(TinkerSmeltery.smelteryController, TinkerSmeltery.searedDrain, TinkerSmeltery.searedDuct, TinkerSmeltery.searedChute)) {
        RetexturedHelper.addTagVariants(addVariant, block, TinkerTags.Items.SMELTERY_BRICKS);
      }
      for (ItemLike block : List.of(TinkerSmeltery.foundryController, TinkerSmeltery.scorchedDrain, TinkerSmeltery.scorchedDuct, TinkerSmeltery.scorchedChute)) {
        RetexturedHelper.addTagVariants(addVariant, block, TinkerTags.Items.FOUNDRY_BRICKS);
      }
    }
    if (Config.CLIENT.showAllAnvilVariants.get()) {
      ((IMaterialItem) TinkerTables.tinkersAnvil.asItem()).addVariants(add::add, "");
      ((IMaterialItem) TinkerTables.scorchedAnvil.asItem()).addVariants(add::add, "");
    }
    if (Config.CLIENT.showFilledFluidTanks.get()) {
      CopperCanItem.addFilledVariants(add::add);
      TankItem.addFilledVariants(add::add);
    }
    for (ItemStack stack : add) {
      registry.addEmiStack(EmiStack.of(stack));
    }

    // fluids from compat that is not present
    List<FluidObject<?>> removeFluids = new ArrayList<>();
    for (SmelteryCompat compat : SmelteryCompat.values()) {
      if (!compat.isPresent()) {
        removeFluids.add(compat.getFluid());
      }
    }
    if (!ModList.get().isLoaded("ceramics")) {
      removeFluids.add(TinkerFluids.moltenPorcelain);
    }
    for (FluidObject<?> fluid : removeFluids) {
      registry.removeEmiStacks(EmiStack.of(fluid.get()));
      registry.removeEmiStacks(EmiStack.of(fluid.asItem()));
    }

    // potion fluids for each potion, replacing the variantless potion fluid
    registry.removeEmiStacks(stack -> stack.getKey() == TinkerFluids.potion.get() && stack.getComponentChanges().isEmpty());
    if (Config.CLIENT.showPotionFluidInJEI.get()) {
      BuiltInRegistries.POTION.holders()
        .filter(holder -> !holder.is(Potions.WATER) && !holder.is(TinkerTags.Potions.HIDDEN_FLUID))
        .map(holder -> PotionFluidType.potionFluid(holder.key(), FluidType.BUCKET_VOLUME))
        .forEach(fluid -> registry.addEmiStack(TConstructEmiHelper.fluid(fluid)));
    }
  }
}
