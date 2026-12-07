package slimeknights.tconstruct.library.tools.nbt;

import com.google.common.collect.ImmutableSet;
import lombok.AccessLevel;
import lombok.Getter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus.Internal;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.common.config.Config;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierHooks;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.modifiers.hook.build.ModifierTraitHook.TraitBuilder;
import slimeknights.tconstruct.library.tools.SlotType;
import slimeknights.tconstruct.library.tools.capability.inventory.ToolInventoryCapability;
import slimeknights.tconstruct.library.tools.capability.inventory.ToolInventoryCapability.InventoryModifierHook;
import slimeknights.tconstruct.library.tools.context.ToolRebuildContext;
import slimeknights.tconstruct.library.tools.definition.ToolDefinition;
import slimeknights.tconstruct.library.tools.definition.ToolDefinitionData;
import slimeknights.tconstruct.library.tools.definition.module.ToolHooks;
import slimeknights.tconstruct.library.tools.definition.module.material.MissingMaterialsToolHook;
import slimeknights.tconstruct.library.tools.helper.TooltipUtil;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.stat.ModifierStatsBuilder;
import slimeknights.tconstruct.library.tools.stat.ToolStats;
import slimeknights.tconstruct.library.utils.LegacyData;
import slimeknights.tconstruct.library.utils.RestrictedCompoundTag;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Class handling parsing all tool related NBT
 */
public class ToolStack implements IToolStackView {
  /** Error messages for when there are not enough remaining modifiers */
  private static final String KEY_VALIDATE_SLOTS = TConstruct.makeTranslationKey("recipe", "modifier.validate_slots");

  // persistent NBT
  /** Tag for list of materials */
  public static final String TAG_MATERIALS = "tic_materials";
  /** Tag for extra arbitrary modifier data */
  public static final String TAG_PERSISTENT_MOD_DATA = "tic_persistent";
  /** Tag for recipe based modifier */
  public static final String TAG_UPGRADES = "tic_upgrades";
  /** Tag marking a tool as broken */
  public static final String TAG_BROKEN = "tic_broken";

  // volatile NBT
  /** Tag for calculated stats */
  public static final String TAG_STATS = "tic_stats";
  /** Tag for tool stat global multipliers */
  protected static final String TAG_MULTIPLIERS = "tic_multipliers";
  /** Tag for arbitrary modifier data rebuilt on stat rebuild */
  public static final String TAG_VOLATILE_MOD_DATA = "tic_volatile_data"; // TODO: consider dropping "_data" from the key for consistency
  /** Tag for merged modifiers of upgrades and traits */
  public static final String TAG_MODIFIERS = "tic_modifiers";
  /** Tag for the {@link #DATA_VERSION} the tool was last rebuilt with */
  public static final String TAG_DATA_VERSION = "tic_data_version";

  /**
   * Version of the data tools are rebuilt with. Before data components, tools rebuilt every time they loaded from NBT, which picked up
   * material, modifier and tool definition changes from updates. Components have no load hook (1.21.1 verifyComponentsAfterLoad also ran on
   * every copy, and 26.3 removed it), so instead tools that were last rebuilt with an older version get rebuilt once by {@link #ensureHasData()}.
   * Bump this when an update changes tool data in a way existing tools need to be rebuilt for.
   * <ul>
   *   <li>1: Tinkers' Construct 3.12 data, the first versioned data</li>
   *   <li>2: Minecraft 26.3, tools mirror their durability into the vanilla damage components, see {@link #updateStackComponents(ItemStack)}</li>
   * </ul>
   */
  public static final int DATA_VERSION = 2;

  // vanilla tags
  public static final String TAG_DAMAGE = "Damage";
  private static final String TAG_UNBREAKABLE = "Unbreakable";
  private static final String TAG_HIDE_FLAGS = "HideFlags";

  /** List of tags to disallow editing for the relevant modifier hooks, disallows all tags we touch. Ignores unbreakable as we only look at that tag for vanilla compat */
  private static final Set<String> RESTRICTED_TAGS = ImmutableSet.of(TAG_MATERIALS, TAG_STATS, TAG_MULTIPLIERS, TAG_PERSISTENT_MOD_DATA, TAG_VOLATILE_MOD_DATA, TAG_UPGRADES, TAG_MODIFIERS, TAG_BROKEN, TAG_DAMAGE, TAG_HIDE_FLAGS, TAG_DATA_VERSION);

  /** Item representing this tool */
  @Getter
  private final Item item;
  /** Tool definition, describing part count and alike */
  @Getter
  private final ToolDefinition definition;
  /** Original tool NBT */
  @Getter(AccessLevel.PROTECTED)
  private CompoundTag nbt;
  /**
   * Item stack backing this tool, if any. When set, all NBT mutations are written back to this stack's
   * {@link ToolDataComponents#TOOL_DATA} component, replacing the legacy behavior of sharing the item's NBT tag.
   * Null for tool stacks created from raw item+definition+NBT (e.g. during stat rebuild from {@link #verifyTag}).
   */
  @Nullable
  private ItemStack stack;
  /**
   * Component value {@link #stack} held the last time this tool stack read or wrote it. Used by
   * {@link #refreshFromStack()} to detect edits made to the same stack through another tool stack view.
   * Null when there is no backing stack, or when the backing stack has no tool data yet.
   */
  @Nullable
  private CompoundTag syncedTag;
  /** Public view of the internal NBT, to give to modifier hooks */
  private RestrictedCompoundTag restrictedNBT;

  // durability
  /** Current damage of the tool, -1 means unloaded */
  private int damage = -1;
  /** If true, tool is broken. Null means unloaded */
  @Nullable
  private Boolean broken;

  // tool data: these properties describe the tool
  /** Data object containing materials */
  @Nullable
  private MaterialNBT materials;
  /** Upgrades are modifiers that come from recipes. Abilities are included with these in NBT */
  @Nullable
  private ModifierNBT upgrades;
  /** Data object containing modifier data that persists on stat rebuild */
  @Nullable
  private ToolDataNBT persistentModData;

  // nbt cache: these values are calculated tool data
  /** Combination of modifiers from upgrades and material traits */
  @Nullable
  private ModifierNBT modifiers;
  /** Data object containing the original tool stats */
  @Nullable
  private StatsNBT stats;
  /** Data object containing stat multipliers for each stat */
  @Nullable
  private MultiplierNBT multipliers;
  /** Data object containing modifier data that is recreated when the modifier list changes */
  @Nullable
  private IModDataView volatileModData;

  /* Creating */
  private ToolStack(Item item, ToolDefinition definition, CompoundTag nbt) {
    this.item = item;
    this.definition = definition;
    this.nbt = nbt;
  }

  /** Writes the current NBT back to the backing item stack's data component, if a backing stack is present */
  private void syncToStack() {
    if (stack != null) {
      // component values must never change after they are set, as stack copies, item resources and transaction snapshots all share them.
      // we keep mutating our own compound, so store a copy. Every mutation of nbt calls this method, so the stack always has the latest data
      CompoundTag copy = nbt.copy();
      ToolDataComponents.setTag(stack, copy);
      syncedTag = copy;
      // damage, broken state and the durability stat all change through here, so keep the vanilla damage components in sync
      updateStackComponents(stack);
    }
  }

  /**
   * Mirrors the tool durability into the vanilla {@link DataComponents#MAX_DAMAGE} and {@link DataComponents#DAMAGE} components of the stack.
   * Since 1.21.2 {@link ItemStack#isDamageableItem()} only checks those components (NeoForge no longer asks the item), and it gates armor damage
   * from attacks, {@link ItemStack#hurtAndBreak(int, net.minecraft.world.entity.LivingEntity, net.minecraft.world.entity.EquipmentSlot)},
   * enchantment effects, mob drop damage and other vanilla durability logic.
   * <p>
   * The tool stats and the damage in the tool data stay the source of truth: Tinkers' items override {@link Item#getMaxDamage(ItemStack)},
   * {@link Item#getDamage(ItemStack)}, {@link Item#setDamage(ItemStack, int)} and {@link Item#damageItem(ItemStack, int, net.minecraft.world.entity.LivingEntity, java.util.function.Consumer)},
   * and the latter returns 0, so vanilla never changes the components itself. The components just mirror the values those methods report.
   * <p>
   * Stackable tools such as the dagger never get the components: vanilla rejects damageable stacks with a max stack size above 1, which would
   * make item resources and container contents drop them. Tinkers' own durability logic does not need them, see {@link slimeknights.tconstruct.library.tools.helper.ToolDamageUtil#isDamageable(ItemStack)}.
   * @param stack  Stack holding this tool
   */
  private void updateStackComponents(ItemStack stack) {
    // the durability tag decides if the tool has durability; before tags load (datagen, client before joining) keep whatever the stack has
    // the item check also skips empty stacks, which report air
    if (stack.getItem() != item || !TinkerTags.isTagsLoaded()) {
      return;
    }
    int durability = getStats().getInt(ToolStats.DURABILITY);
    if (durability > 0 && item.getDefaultMaxStackSize() == 1 && hasTag(TinkerTags.Items.DURABILITY)) {
      // same values as ToolDamageUtil#getFakeMaxDamage and getDamage: when broken, max damage is one above the damage so vanilla never deletes the tool
      setComponent(stack, DataComponents.MAX_DAMAGE, isBroken() ? durability + 1 : durability);
      setComponent(stack, DataComponents.DAMAGE, Math.max(0, getDamage()));
    } else {
      // no durability, so not damageable in vanilla either
      setComponent(stack, DataComponents.MAX_DAMAGE, null);
      setComponent(stack, DataComponents.DAMAGE, null);
    }
  }

  /**
   * Sets a component on the stack if it changed. Skipping unchanged values avoids copying a component patch shared with stack copies.
   * @param stack  Stack to update
   * @param type   Component type
   * @param value  New value, null resets the component to the item default (removing it from the patch)
   */
  private static <T> void setComponent(ItemStack stack, DataComponentType<T> type, @Nullable T value) {
    if (value == null) {
      value = stack.getPrototype().get(type);
    }
    if (!Objects.equals(stack.get(type), value)) {
      stack.set(type, value);
    }
  }


  /**
   * Creates a new tool stack from item and NBT
   * @param item        Item instance
   * @param definition  Item tool definition
   * @param nbt         Tool stack NBT
   * @return  Tool stack instance
   */
  public static ToolStack from(Item item, ToolDefinition definition, CompoundTag nbt) {
    return new ToolStack(item, definition, nbt);
  }

  /**
   * Creates a tool stack from an item stack
   * @param stack    Base stack
   * @param copyNbt  If true, NBT is copied from the stack
   * @return  Tool stack
   */
  private static ToolStack from(ItemStack stack, boolean copyNbt) {
    Item item = stack.getItem();
    ToolDefinition definition = item instanceof IModifiable mod
                                ? mod.getToolDefinition()
                                : ToolDefinition.EMPTY;
    // in 1.21 tool data lives in the TOOL_DATA data component rather than the item NBT tag
    CompoundTag stored = ToolDataComponents.getTag(stack);
    CompoundTag nbt;
    ToolStack tool;
    if (stored == null) {
      nbt = new CompoundTag();
      if (!copyNbt) {
        // only a wrongly made tool will have an empty definition. check preferred to a tag check as tags may not be loaded when this is first called
        if (definition != ToolDefinition.EMPTY) {
          // store an empty compound onto the component so the tool stack and item stack stay in sync
          // both damage and tag verification are done later, doing so now causes us to recursively call this method (though not infinite)
          // a separate instance as component values must not change after being set, and we mutate nbt
          stored = new CompoundTag();
          ToolDataComponents.setTag(stack, stored);
          // no need to set the damage value, if the tool wanted it set the stack would have had a tag already
        } else {
          switch (Config.COMMON.logInvalidToolStack.get()) {
            case STACKTRACE ->
              TConstruct.LOG.warn("Tool stack constructed using non-modifiable tool, this may cause issues as it has no NBT. Stacktrace can be disabled in config.", new Exception("Stack trace"));
            case WARNING ->
              TConstruct.LOG.warn("Tool stack constructed using non-modifiable tool, this may cause issues as it has no NBT. To debug this issue or disable the warning, use logInvalidToolStack in the config.");
          }
        }
      }
    } else {
      // mutations should be local to the tool stack, copy out of the component (which is treated as immutable) and write back on change
      nbt = stored.copy();
      // item and fluid stacks stored in a tool built by an older version are in that version's format
      if (isOutdated(nbt)) {
        LegacyData.upgradeToolContents(nbt);
      }
    }
    tool = from(item, definition, nbt);
    // a non-copied tool stack writes its mutations back to the source stack, mirroring the legacy shared-tag behavior
    if (!copyNbt) {
      tool.stack = stack;
      tool.syncedTag = stored;
    }
    return tool;
  }

  /**
   * Creates a tool stack from the given item stack, not copying NBT
   * @param stack  Stack
   * @return  Tool stack
   */
  public static ToolStack from(ItemStack stack) {
    return from(stack, false);
  }

  /**
   * Creates a tool stack from the given item stack, copying the NBT
   * @param stack  Stack
   * @return  Tool stack
   */
  public static ToolStack copyFrom(ItemStack stack) {
    return from(stack, true);
  }

  /**
   * Creates a new tool stack for a completely new tool
   * @param item        Item
   * @param definition  Tool definition
   * @param materials  Materials list
   * @return  Tool stack
   */
  public static ToolStack createTool(Item item, ToolDefinition definition, MaterialNBT materials) {
    ToolStack tool = from(item, definition, new CompoundTag());
    // set cached to empty, saves a NBT lookup or two
    tool.damage = 0;
    tool.broken = false;
    tool.upgrades = ModifierNBT.EMPTY;
    // update the materials, this will also rebuild the stats
    tool.setMaterials(materials);
    return tool;
  }

  /**
   * Creates a copy of this tool to prevent modifications to the original.
   * Will copy over cached parsed NBT when possible, making this more efficient than calling {@link #copyFrom(ItemStack)}.
   * @return  Copy of this tool
   */
  public ToolStack copy() {
    ToolStack tool = from(item, definition, nbt.copy());
    // copy over relevant loaded data
    tool.damage = this.damage;
    tool.broken = this.broken;
    tool.materials = this.materials;
    tool.upgrades = this.upgrades;
    tool.modifiers = this.modifiers;
    tool.stats = this.stats;
    // skipping mod data as those are mutable, so not safe to share the same instance
    return tool;
  }

  /** Clears all cached data, used with capabilities to prevent cached data from being out of sync due to external changes */
  public void clearCache() {
    this.damage = -1;
    this.broken = null;
    this.materials = null;
    this.upgrades = null;
    this.modifiers = null;
    this.stats = null;
    this.multipliers = null;
    this.volatileModData = null;
    this.persistentModData = null;
  }

  /** Updates the tool stack instance to match the given item stack */
  @Internal
  public void refreshTag(ItemStack stack) {
    // read the tool data from the component; copy it out so mutations stay local and write back on change
    CompoundTag stored = ToolDataComponents.getTag(stack);
    if (stored == null) {
      // separate instances, as component values must not change after being set and we mutate nbt
      stored = new CompoundTag();
      ToolDataComponents.setTag(stack, stored);
      this.nbt = new CompoundTag();
    } else {
      this.nbt = stored.copy();
    }
    this.syncedTag = stored;
    this.stack = stack;
    // the old restricted view wraps the compound we just replaced, drop it so it gets rebuilt around the new data
    this.restrictedNBT = null;
    clearCache();
  }

  /**
   * Re-reads the tool data from the backing item stack when another tool stack view has replaced it since this view
   * last read or wrote it, discarding values cached from the older data. Does nothing when there is no backing stack
   * or when the data is unchanged, so it is cheap to call defensively.
   * <p>
   * Before data components, a tool stack shared its compound with the item stack, so edits made through a second view
   * of the same stack were visible here immediately. Component values are treated as immutable, so each view now holds
   * a private copy and flushes the whole copy back on mutation, which lets a long lived view silently undo those edits.
   * Call this after handing the backing stack to code that may edit the tool and before mutating this view again.
   */
  public void refreshFromStack() {
    if (stack != null) {
      CompoundTag current = ToolDataComponents.getTag(stack);
      // identity compare: a different instance means something replaced the component since we last synced
      if (current != null && current != syncedTag) {
        refreshTag(stack);
      }
    }
  }

  /** Creates an item stack from this tool stack */
  public ItemStack createStack(int size) {
    ItemStack stack = new ItemStack(item, size);
    // store the tool data onto the component to avoid going through verifyTagAfterLoad and rebuilding stats again
    // the new stack gets its own copy: in 1.20.1 it shared the tag, but ItemStack#copy copied the tag, so callers that build
    // several stacks from one tool stack (such as part swapping displays) got separate stacks. Item stack copies now share
    // component values, so a shared tag made every such stack show the last change made to the tool stack.
    ToolDataComponents.setTag(stack, nbt.copy());
    updateStackComponents(stack);
    // damage value is already enforced via the stack creation above
    return stack;
  }

  /** Creates an item stack from this tool stack */
  public ItemStack createStack() {
    return createStack(1);
  }

  /**
   * Sets the NBT on the given stack
   * @param stack  Stack instance
   * @return  New NBT
   */
  public ItemStack updateStack(ItemStack stack) {
    return updateStack(stack, true);
  }

  /**
   * Sets the NBT on the given stack
   * @param stack  Stack instance
   * @param copyNBT  If true, copies the NBT
   * @return  New NBT
   */
  public ItemStack updateStack(ItemStack stack, boolean copyNBT) {
    if (stack.getItem() != item) {
      throw new IllegalArgumentException("Wrong item in stack");
    }
    // store the tool data onto the component to avoid going through verifyTagAfterLoad and rebuilding stats again
    CompoundTag tag = copyNBT ? nbt.copy() : nbt;
    // ensure the damage value is set on the stack for the sake of stacking, since bypassing the vanilla setter skips that
    if (!(tag.get(TAG_DAMAGE) instanceof NumericTag) && stack.getItem().isDamageable(stack)) {
      tag.putInt(TAG_DAMAGE, 0);
    }
    ToolDataComponents.setTag(stack, tag);
    updateStackComponents(stack);
    return stack;
  }

  /** Creates a stack a copy of the given stack */
  public ItemStack copyStack(ItemStack stack) {
    return updateStack(stack.copy(), false);
  }

  /** Creates a stack a copy of the given stack with size no greater than the passed amount */
  public ItemStack copyStack(ItemStack stack, int size) {
    return updateStack(stack.copyWithCount(size), false);
  }

  /**
   * Gets a restricted view of the tools NBT
   * @return  Tool NBT without access to internal tags
   */
  public RestrictedCompoundTag getRestrictedNBT() {
    if (restrictedNBT == null) {
      restrictedNBT = new RestrictedCompoundTag(nbt, RESTRICTED_TAGS);
    }
    return restrictedNBT;
  }

  @Override
  public boolean isSameStack(ItemStack stack) {
    // non-copied tool stacks track their backing stack instance, so changes are mirrored via the data component
    // item check allows empty as empty stacks change their item to air. This won't false positive with ItemStack#EMPTY as the backing stack won't match.
    return this.stack == stack && (stack.isEmpty() || stack.getItem() == item);
  }


  /* Durability */

  /**
   * Checks if this tool is currently broken
   * @return  True if broken
   */
  @Override
  public boolean isBroken() {
    if (broken == null) {
      broken = nbt.getBooleanOr(TAG_BROKEN, false);
    }
    return broken;
  }

  @Override
  public boolean isUnbreakable() {
    // 1.21: vanilla unbreakable moved from the "Unbreakable" NBT flag (which lived on the item's root tag,
    // not our CUSTOM_DATA-backed nbt) to DataComponents.UNBREAKABLE. Read it from the backing stack.
    return stack != null && stack.has(DataComponents.UNBREAKABLE);
  }

  /**
   * Sets the broken state on the tool
   * @param broken  New broken value
   */
  protected void setBrokenRaw(boolean broken) {
    this.broken = broken;
    nbt.putBoolean(TAG_BROKEN, broken);
    syncToStack();
  }

  /**
   * Breaks the tool
   */
  protected void breakTool() {
    setDamage(getStats().getInt(ToolStats.DURABILITY));
  }

  /**
   * Gets damage, ignoring broken checks
   * @return  Damage ignoring broken state
   */
  protected int getDamageRaw() {
    if (damage == -1) {
      damage = nbt.getIntOr(TAG_DAMAGE, 0);
    }
    return damage;
  }

  /**
   * Gets the tools current damage from NBT
   * @return  Current damage
   */
  @Override
  public int getDamage() {
    // if broken, return full damage
    int durability = getStats().getInt(ToolStats.DURABILITY);
    if (isBroken()) {
      return durability;
    }
    // ensure we never return a number larger than max
    return Math.min(getDamageRaw(), durability - 1);
  }

  /**
   * Gets the current durability remaining for this tool
   * @return  Tool durability
   */
  @Override
  public int getCurrentDurability() {
    if (isBroken()) {
      return 0;
    }
    // ensure we never return a number smaller than 0
    return Math.max(0, getStats().getInt(ToolStats.DURABILITY) - getDamageRaw());
  }

  /**
   * Sets the tools damage
   * @param  damage  New damage
   */
  @Override
  public void setDamage(int damage) {
    int durability = getStats().getInt(ToolStats.DURABILITY);
    if (damage >= durability) {
      damage = Math.max(0, durability);
      setBrokenRaw(true);
    } else {
      setBrokenRaw(false);
    }
    this.damage = damage;
    nbt.putInt(TAG_DAMAGE, damage);
    syncToStack();
  }

  /* Stats */

  /**
   * Gets the tool stats if parsed, or parses from NBT if not yet parsed
   * @return stats
   */
  @Override
  public StatsNBT getStats() {
    if (stats == null) {
      stats = StatsNBT.readFromNBT(nbt.get(TAG_STATS));
    }
    return stats;
  }

  /**
   * Sets the tool stats, and stores it in NBT
   * @param stats  Stats instance
   */
  protected void setStats(StatsNBT stats) {
    this.stats = stats;
    nbt.put(TAG_STATS, stats.serializeToNBT());
    syncToStack();
    // if we no longer have enough durability, decrease the damage and mark it broken
    int newMax = getStats().getInt(ToolStats.DURABILITY);
    if (getDamageRaw() >= newMax) {
      setDamage(newMax);
    }
  }

  @Override
  public MultiplierNBT getMultipliers() {
    if (multipliers == null) {
      multipliers = MultiplierNBT.readFromNBT(nbt.get(TAG_MULTIPLIERS));
    }
    return multipliers;
  }

  /**
   * Sets the tool multipliers, and stores it in NBT
   * @param multipliers  Stats instance
   */
  protected void setMultipliers(MultiplierNBT multipliers) {
    if (multipliers.getContainedStats().isEmpty()) {
      this.multipliers = MultiplierNBT.EMPTY;
      nbt.remove(TAG_MULTIPLIERS);
    } else {
      this.multipliers = multipliers;
      nbt.put(TAG_MULTIPLIERS, multipliers.serializeToNBT());
    }
    syncToStack();
  }


  /* Materials */

  @Override
  public MaterialNBT getMaterials() {
    if (!getDefinition().hasMaterials()) {
      return MaterialNBT.EMPTY;
    }
    if (materials == null) {
      materials = MaterialNBT.readFromNBT(nbt.get(TAG_MATERIALS));
    }
    return materials;
  }

  /**
   * Sets the materials without updating the tool stats
   * @param materials  New materials
   */
  protected void setMaterialsRaw(MaterialNBT materials) {
    this.materials = materials;
    if (materials == MaterialNBT.EMPTY) {
      this.nbt.remove(TAG_MATERIALS);
    } else {
      this.nbt.put(TAG_MATERIALS, materials.serializeToNBT());
    }
    syncToStack();
  }

  /**
   * Sets the materials on this tool stack, updating tool stats
   * @param materials  New materials NBT
   */
  public void setMaterials(MaterialNBT materials) {
    setMaterialsRaw(materials);
    rebuildStats();
  }

  /**
   * Replaces the material at the given index
   * @param index        Index to replace
   * @param replacement  New material
   * @throws IndexOutOfBoundsException  If the index is invalid
   */
  public void replaceMaterial(int index, MaterialVariant replacement) {
    setMaterials(getMaterials().replaceMaterial(index, replacement));
  }

  /**
   * Replaces the material at the given index
   * @param index        Index to replace
   * @param replacement  New material
   * @throws IndexOutOfBoundsException  If the index is invalid
   */
  public void replaceMaterial(int index, MaterialVariantId replacement) {
    setMaterials(getMaterials().replaceMaterial(index, replacement));
  }


  /* Modifiers */

  /**
   * Gets a list of modifiers added from recipes.
   * In general you should use {@link #getModifiers()} when performing modifier actions to include traits.
   * @return  Recipe modifier list
   */
  @Override
  public ModifierNBT getUpgrades() {
    if (upgrades == null) {
      upgrades = ModifierNBT.readFromNBT(nbt.get(TAG_UPGRADES));
    }
    return upgrades;
  }

  /**
   * Updates the upgrades list on the tool
   * @param modifiers  New upgrades
   */
  public void setUpgrades(ModifierNBT modifiers) {
    this.upgrades = modifiers;
    nbt.put(TAG_UPGRADES, modifiers.serializeToNBT());
    syncToStack();
    rebuildStats();
  }

  /**
   * Adds a single modifier to this tool
   * @param modifier  Modifier to add
   * @param level     Level to add
   */
  public void addModifier(ModifierId modifier, int level) {
    if (level <= 0) {
      throw new IllegalArgumentException("Invalid level, must be above 0");
    }
    setUpgrades(getUpgrades().withModifier(modifier, level));
  }

  /**
   * Adds a single modifier to this tool
   * @param modifier  Modifier to add
   * @param amount    Amount to add
   * @param needed    Amount needed for a full level
   */
  public void addModifierAmount(ModifierId modifier, int amount, int needed) {
    if (needed <= 0) {
      throw new IllegalArgumentException("Invalid needed, must be above 0");
    }
    if (amount > 0) {
      setUpgrades(getUpgrades().addAmount(modifier, amount, needed));
    }
  }

  /**
   * Removes a single modifier to this tool
   * @param modifier  Modifier to remove
   * @param level     Level to remove
   */
  public void removeModifier(ModifierId modifier, int level) {
    if (level <= 0) {
      throw new IllegalArgumentException("Invalid level, must be above 0");
    }
    ModifierNBT newModifiers = getUpgrades().withoutModifier(modifier, level);
    this.upgrades = newModifiers;
    nbt.put(TAG_UPGRADES, newModifiers.serializeToNBT());
    syncToStack();
    rebuildStats();
  }

  @Override
  public ModifierNBT getModifiers() {
    if (modifiers == null) {
      modifiers = ModifierNBT.readFromNBT(nbt.get(TAG_MODIFIERS));
    }
    return modifiers;
  }

  /**
   * Updates the list of all modifiers in NBT, called in {@link #rebuildStats()}
   * @param modifiers  New modifiers
   */
  protected void setModifiers(ModifierNBT modifiers) {
    this.modifiers = modifiers;
    nbt.put(TAG_MODIFIERS, this.modifiers.serializeToNBT());
    syncToStack();
  }


  /* Data */

  @Override
  public ToolDataNBT getPersistentData() {
    if (persistentModData == null) {
      // parse if the tag already exists
      if (nbt.get(TAG_PERSISTENT_MOD_DATA) instanceof CompoundTag persistent) {
        // the compound is a live child of nbt, so mutations land on nbt; the dirty callback flushes to the component
        persistentModData = ToolDataNBT.readFromNBT(persistent, this::syncToStack);
      } else {
        // if no tag exists, create it
        CompoundTag tag = new CompoundTag();
        nbt.put(TAG_PERSISTENT_MOD_DATA, tag);
        persistentModData = ToolDataNBT.readFromNBT(tag, this::syncToStack);
      }
    }
    return persistentModData;
  }

  @Override
  public IModDataView getVolatileData() {
    if (volatileModData == null) {
      // parse if the tag already exists
      if (nbt.get(TAG_VOLATILE_MOD_DATA) instanceof CompoundTag volatileData) {
        volatileModData = ToolDataNBT.readFromNBT(volatileData);
      } else {
        // if no tag exists, return empty
        volatileModData = IModDataView.EMPTY;
      }
    }
    return volatileModData;
  }

  /**
   * Updates the volatile mod data in NBT, called in {@link #rebuildStats()}
   * @param modData  New data
   */
  protected void setVolatileModData(ToolDataNBT modData) {
    CompoundTag data = modData.getData();
    if (data.isEmpty()) {
      volatileModData = IModDataView.EMPTY;
      nbt.remove(TAG_VOLATILE_MOD_DATA);
    } else {
      volatileModData = modData;
      nbt.put(TAG_VOLATILE_MOD_DATA, data);
    }
    syncToStack();
  }


  /* Utilities */

  @Nullable
  public Component tryValidate() {
    // first check slot counts
    for (SlotType slotType : SlotType.getAllSlotTypes()) {
      if (getFreeSlots(slotType) < 0) {
        return Component.translatable(KEY_VALIDATE_SLOTS, slotType.getDisplayName());
      }
    }
    // next, ensure modifiers validate
    Component result;
    for (ModifierEntry entry : getModifiers()) {
      result = entry.getHook(ModifierHooks.VALIDATE).validate(this, entry);
      if (result != null) {
        return result;
      }
    }
    // some validations should only run if the modifier was crafted on the tool
    for (ModifierEntry entry : getUpgrades()) {
      result = entry.getHook(ModifierHooks.VALIDATE_UPGRADE).validate(this, entry);
      if (result != null) {
        return result;
      }
    }
    return null;
  }

  /**
   * Called on inventory tick to ensure the tool has all required data including materials and starting slots, prevents tools with no stats from existing.
   * Also rebuilds tools last built with an older {@link #DATA_VERSION} once, see {@link #isOutdated(CompoundTag)}.
   */
  public void ensureHasData() {
    // if we try initializing before datapacks load we will get garbage data
    if (definition.isDataLoaded()) {
      // tools saved by an older version still have the traits, stats and materials of the data they were built with
      boolean outdated = isOutdated(nbt);
      if (outdated) {
        resolveMaterialRedirects();
        // item and fluid stacks stored in the tool were saved by the version that last built it
        LegacyData.upgradeToolContents(nbt);
      }
      // check if missing materials; either means we have none, too few, or some that the tool definition remaps
      MissingMaterialsToolHook missingMaterials = definition.getHook(ToolHooks.MISSING_MATERIALS);
      boolean needsMaterials = definition.hasMaterials() && (!NbtTypeHelper.contains(nbt, TAG_MATERIALS, Tag.TAG_LIST) || missingMaterials.needsMaterials(definition, NbtTypeHelper.getList(nbt, TAG_MATERIALS, Tag.TAG_STRING)));
      // build data if we either lack data (signified by no stats), we lack materials but expect them, or the data is outdated
      if (needsMaterials || outdated || !isInitialized(nbt)) {
        // randomize materials if missing
        if (needsMaterials) {
          setMaterialsRaw(missingMaterials.fillMaterials(definition, getMaterials(), RandomSource.create()));
        }
        rebuildStats();
        // tools stored inside this tool never tick, so update them along with this tool. Skipped if the rebuild did not happen
        if (outdated && !isOutdated(nbt)) {
          updateStoredTools();
        }
      }
    }
  }

  /** Replaces any materials on this tool that redirect to another material, as tools did on load before data components */
  private void resolveMaterialRedirects() {
    if (MaterialRegistry.isFullyLoaded() && NbtTypeHelper.contains(nbt, TAG_MATERIALS, Tag.TAG_LIST)) {
      MaterialIdNBT stored = MaterialIdNBT.readFromNBT(NbtTypeHelper.getList(nbt, TAG_MATERIALS, Tag.TAG_STRING));
      MaterialIdNBT resolved = stored.resolveRedirects();
      if (resolved != stored) {
        resolved.updateNBT(nbt);
        materials = null;
        syncToStack();
      }
    }
  }

  /** Rebuilds outdated tools stored in this tool's inventories, such as ammo in a quiver */
  private void updateStoredTools() {
    for (ModifierEntry entry : getModifierList()) {
      InventoryModifierHook inventory = entry.getHook(ToolInventoryCapability.HOOK);
      int slots = inventory.getSlots(this, entry);
      for (int i = 0; i < slots; i++) {
        ItemStack stored = inventory.getStack(this, entry, i);
        if (updateDataVersion(stored)) {
          inventory.setStack(this, entry, i, stored);
        }
      }
    }
  }

  /**
   * Recalculates any relevant cached data. Called after either the materials or modifiers list changes
   */
  public void rebuildStats() {
    // quick safety checks: to rebuild stats we need
    // * tool definition (contains stats and traits)
    // * material registry (to fetch material stats and traits)
    // * modifier registry (run relevant modifier hooks)
    // * item tags (control tool behaviors in various places)
    // if any of these are missing, attempting to rebuild stats may corrupt the tool's state (persistent data, damage, broken)
    if (!definition.isDataLoaded() || !MaterialRegistry.isFullyLoaded() || !ModifierManager.INSTANCE.isDynamicModifiersLoaded() || !TinkerTags.isTagsLoaded()) {
      return;
    }

    // add tool slots to volatile data, ensures it is there even from an empty tool, and properly updates on datapack update
    ToolDefinitionData toolData = getDefinitionData();

    // first, determine the list of modifiers, this is done in a couple stages
    // we start by cloning upgrades and adding tool traits and material traits
    MaterialNBT materials = getMaterials();
    ModifierNBT.Builder modBuilder = ModifierNBT.builder();
    modBuilder.add(getUpgrades());
    toolData.getHook(ToolHooks.TOOL_TRAITS).addTraits(definition, materials, modBuilder);
    ModifierNBT beforeTraits = modBuilder.build();

    // temporary context while we add modifier traits, will recreate if we have modifiers
    // clear out volatile data, mostly affects the volatile data hook
    ToolRebuildContext context = new ToolRebuildContext(item, definition, materials, getUpgrades(), beforeTraits, getPersistentData());

    // if we have modifiers, apply modifier traits, saves creating some builders if empty
    List<ModifierEntry> modifierList = Collections.emptyList();
    if (beforeTraits.isEmpty()) {
      // if no modifiers, just clear modifiers
      setModifiers(ModifierNBT.EMPTY);
    } else {
      modBuilder = ModifierNBT.builder();
      TraitBuilder traitBuilder = new TraitBuilder(context, modBuilder);
      traitBuilder.add(beforeTraits);

      // set the final modifier list on the tool
      ModifierNBT allMods = modBuilder.build();
      setModifiers(allMods);
      modifierList = allMods.getModifiers();
      // context for further modifier hooks
      context = context.withModifiers(allMods);
    }

    // build volatile data first, it's a parameter to the other hooks
    ToolDataNBT volatileData = new ToolDataNBT();
    toolData.getHook(ToolHooks.VOLATILE_DATA).addVolatileData(context, volatileData);
    for (ModifierEntry entry : modifierList) {
      entry.getHook(ModifierHooks.VOLATILE_DATA).addVolatileData(context, entry, volatileData);
    }
    setVolatileModData(volatileData);

    // regular stats last so we can include volatile data
    ModifierStatsBuilder statBuilder = ModifierStatsBuilder.builder();
    toolData.getHook(ToolHooks.TOOL_STATS).addToolStats(context, statBuilder);
    for (ModifierEntry entry : modifierList) {
      entry.getHook(ModifierHooks.TOOL_STATS).addToolStats(context, entry, statBuilder);
    }
    setStats(statBuilder.build());
    setMultipliers(statBuilder.buildMultipliers());

    // finally, update raw data, called last to make the parameters more convenient mostly, plus no other hooks should be responding to this data
    for (ModifierEntry entry : modifierList) {
      entry.getHook(ModifierHooks.RAW_DATA).addRawData(this, entry, getRestrictedNBT());
    }
    // mark the tool as built with the current data so ensureHasData does not rebuild it again
    nbt.putInt(TAG_DATA_VERSION, DATA_VERSION);
    // flush any raw data mutations (which write directly to nbt via the restricted tag) back to the backing stack
    syncToStack();
  }


  /* Static helpers */

  /**
   * Checks if the given tool stats have been initialized, used as a marker to indicate slots are not yet applied
   * @param stack  Stack to check
   * @return  True if initialized
   */
  public static boolean isInitialized(ItemStack stack) {
    CompoundTag tag = ToolDataComponents.getTag(stack);
    return tag != null && isInitialized(tag);
  }

  /**
   * Checks if the given tool stats have been initialized, used as a marker to indicate slots are not yet applied
   * @param tag  Tag to check
   * @return  True if initialized
   */
  public static boolean isInitialized(CompoundTag tag) {
    return tag.get(TAG_STATS) instanceof CompoundTag;
  }

  /**
   * Checks if the given tool data was last rebuilt with an older {@link #DATA_VERSION} and needs a one time rebuild.
   * Uninitialized tools are handled by {@link #ensureHasData()} as before, and display tools (e.g. in JEI) are never rebuilt.
   * @param tag  Tool data
   * @return  True if the tool needs a rebuild
   */
  public static boolean isOutdated(CompoundTag tag) {
    return tag.getIntOr(TAG_DATA_VERSION, 0) < DATA_VERSION && isInitialized(tag) && !tag.getBooleanOr(TooltipUtil.KEY_DISPLAY, false);
  }

  /**
   * Rebuilds the tool in the given stack if it was last built with an older {@link #DATA_VERSION}. Use for tools that load without
   * ticking in an inventory, such as tools in chests. Cheap for current tools and non-tools, so safe to call on any loaded stack.
   * @param stack  Stack to update, modified in place
   * @return  True if the tool was outdated and got rebuilt
   */
  public static boolean updateDataVersion(ItemStack stack) {
    if (stack.getItem() instanceof IModifiable) {
      CompoundTag tag = ToolDataComponents.getTag(stack);
      if (tag != null && isOutdated(tag)) {
        ToolStack tool = ToolStack.from(stack);
        tool.ensureHasData();
        return !isOutdated(tool.nbt);
      }
    }
    return false;
  }

  /**
   * Ensures the given item stack is initialized. Called in crafting hooks
   * @param stack ItemStack to initialize
   */
  public static void ensureInitialized(ItemStack stack) {
    if (stack.getItem() instanceof IModifiable modifiable) {
      ensureInitialized(stack, modifiable.getToolDefinition());
    }
  }

  /**
   * Ensures the given item stack is initialized. Intended to be called in {@link Item#onCraftedBy(ItemStack, Player)}
   * @param stack           ItemStack to initialize
   * @param toolDefinition  Tool definition
   */
  public static void ensureInitialized(ItemStack stack, ToolDefinition toolDefinition) {
    // must be loaded
    if (!toolDefinition.isDataLoaded()) {
      return;
    }
    CompoundTag tag = ToolDataComponents.getTag(stack);
    // already initialized? nothing to do
    if (tag != null && isInitialized(tag)) {
      return;
    }
    // time to initialize
    ToolStack.from(stack).ensureHasData();
  }

  /**
   * Rebuilds the item stack when loaded from NBT
   * stops things from being wrong if modifiers or materials change
   * @param item        Item to build
   * @param tag         Stack tag
   * @param definition  Tool definition
   */
  public static void verifyTag(Item item, CompoundTag tag, ToolDefinition definition) {
    // this function is sometimes called before datapack contents load, do nothing then
    if (tag.getBooleanOr(TooltipUtil.KEY_DISPLAY, false)) {
      return;
    }

    // resolve all material redirects
    boolean hasMaterials = MaterialRegistry.isFullyLoaded() && NbtTypeHelper.contains(tag, ToolStack.TAG_MATERIALS, Tag.TAG_LIST);
    if (hasMaterials) {
      MaterialIdNBT stored = MaterialIdNBT.readFromNBT(NbtTypeHelper.getList(tag, ToolStack.TAG_MATERIALS, Tag.TAG_STRING));
      MaterialIdNBT resolved = stored.resolveRedirects();
      if (resolved != stored) {
        resolved.updateNBT(tag);
      }
    }
    // only rebuild stats if we either have materials, or we don't need materials
    if (definition.isDataLoaded() && (hasMaterials || !definition.hasMaterials())) {
      ToolStack.from(item, definition, tag).rebuildStats();
    }
  }
}
