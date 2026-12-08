package slimeknights.tconstruct.library.utils;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Upgrades data saved by older versions: Tinkers' Construct on Minecraft 1.20.1 (Forge) and Neo Tinkers' on Minecraft 1.21.1.
 * <p>
 * Minecraft upgrades the item stacks it knows about (player inventories, vanilla containers, entities), but item stacks inside Tinkers
 * block entities and inside tool data are Tinkers' own data, so nothing upgrades them. 26.3 has no item load hook, so:
 * <ul>
 *   <li>Tinkers block entities are upgraded when Minecraft upgrades the chunk holding them, see {@link #upgradeBlockEntity(CompoundTag, int)}.
 *   Item stacks go through Minecraft's own data fixer from the version the chunk was saved with.</li>
 *   <li>Tool data that 1.20.1 saved in the item tag (moved to {@code minecraft:custom_data} by the upgrade) is read from there until the tool
 *   is first rebuilt, see {@link #legacyToolData(DataComponentGetter)}.</li>
 *   <li>Item stacks stored inside tool data are upgraded when the tool is rebuilt for the current data version, see {@link #upgradeToolContents(CompoundTag)}.</li>
 * </ul>
 * Forge fluid stacks ({@code FluidName}, {@code Amount}, {@code Tag}) are converted to the current format; tanks nest the fluid under {@code Fluid}.
 */
public final class LegacyData {
  private LegacyData() {}

  /** Data version of Minecraft 1.20.1 */
  public static final int DATA_VERSION_1_20_1 = 3465;
  /** Data version of Minecraft 1.21.1 */
  public static final int DATA_VERSION_1_21_1 = 3955;
  /** Tool data key holding the data version the item stacks stored in the tool were saved with */
  public static final String TAG_ITEM_VERSION = "tic_item_version";
  private static final String TOOL_PREFIX = "tic_";
  private static final String CUSTOM_DATA = "minecraft:custom_data";

  private static int currentVersion() {
    return SharedConstants.getCurrentVersion().dataVersion().version();
  }


  /* Item stacks */

  /** Checks if the tag is an item stack in the 1.20.1 format */
  public static boolean isLegacyItem(@Nullable CompoundTag tag) {
    return tag != null && tag.get("Count") instanceof NumericTag && !tag.contains("count") && tag.get("id") instanceof StringTag;
  }

  /** Checks if the tag looks like an item stack in any version */
  private static boolean isItem(CompoundTag tag) {
    return tag.get("id") instanceof StringTag && (tag.get("count") instanceof NumericTag || tag.get("Count") instanceof NumericTag);
  }

  /**
   * Upgrades an item stack tag saved by an older version to the current format, keeping extra keys such as {@code Slot}.
   * @param tag          Item stack tag
   * @param fromVersion  Data version the tag was saved with, ignored for tags in the 1.20.1 format
   * @return  Upgraded tag, or the tag itself if nothing changed
   */
  public static CompoundTag upgradeItem(CompoundTag tag, int fromVersion) {
    int version = isLegacyItem(tag) ? DATA_VERSION_1_20_1 : fromVersion;
    if (version >= currentVersion() || !isItem(tag)) {
      return tag;
    }
    try {
      Tag fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag.copy()), version, currentVersion()).getValue();
      if (fixed instanceof CompoundTag compound) {
        migrateToolTag(compound, version);
        upgradeTankItem(compound);
        return compound;
      }
    } catch (RuntimeException e) {
      TConstruct.LOG.error("Failed to upgrade item stack saved with data version {}: {}", version, tag, e);
    }
    return tag;
  }

  /** Upgrades an item stack tag in the 1.20.1 format, returns the tag itself for any other tag */
  public static CompoundTag upgradeItem(CompoundTag tag) {
    return isLegacyItem(tag) ? upgradeItem(tag, DATA_VERSION_1_20_1) : tag;
  }


  /** Tank items saved by 1.20.1 hold a Forge fluid stack in the {@code tank} custom data, which the world upgrade does not know */
  private static void upgradeTankItem(CompoundTag stack) {
    CompoundTag components = stack.getCompoundOrEmpty("components");
    CompoundTag custom = components.getCompoundOrEmpty(CUSTOM_DATA);
    CompoundTag tank = custom.getCompoundOrEmpty(NBTTags.TANK);
    if (isLegacyFluid(tank)) {
      custom.put(NBTTags.TANK, upgradeTank(tank));
      components.put(CUSTOM_DATA, custom);
      stack.put("components", components);
    }
  }


  /* Fluid stacks */

  /** Checks if the tag is a Forge 1.20.1 fluid stack */
  public static boolean isLegacyFluid(@Nullable CompoundTag tag) {
    return tag != null && tag.get("FluidName") instanceof StringTag;
  }

  /** Converts a Forge 1.20.1 fluid stack tag to the current fluid stack format. Returns the tag itself if it is not legacy. */
  public static CompoundTag upgradeFluid(CompoundTag tag) {
    if (!isLegacyFluid(tag)) {
      return tag;
    }
    int amount = tag.getIntOr("Amount", 0);
    String name = tag.getStringOr("FluidName", "");
    if (amount <= 0 || name.isEmpty() || "minecraft:empty".equals(name)) {
      return new CompoundTag();
    }
    CompoundTag fluid = new CompoundTag();
    fluid.putString("id", name);
    fluid.putInt("amount", amount);
    CompoundTag data = tag.getCompoundOrEmpty("Tag").copy();
    if (!data.isEmpty()) {
      CompoundTag components = new CompoundTag();
      // potion fluids stored the potion like a potion item did
      String potionId = data.getStringOr("Potion", "");
      if (!potionId.isEmpty() || data.contains("CustomPotionColor")) {
        CompoundTag potion = new CompoundTag();
        if (!potionId.isEmpty()) {
          potion.putString("potion", potionId);
        }
        data.getInt("CustomPotionColor").ifPresent(color -> potion.putInt("custom_color", color));
        components.put("minecraft:potion_contents", potion);
        data.remove("Potion");
        data.remove("CustomPotionColor");
      }
      if (!data.isEmpty()) {
        components.put(CUSTOM_DATA, data);
      }
      if (!components.isEmpty()) {
        fluid.put("components", components);
      }
    }
    return fluid;
  }

  /**
   * Upgrades a tank tag. Forge 1.20.1 tanks wrote the fluid keys directly into the tank tag, current tanks nest them under {@code Fluid}.
   * Returns the tag itself if it is not legacy.
   */
  public static CompoundTag upgradeTank(CompoundTag tag) {
    if (!isLegacyFluid(tag)) {
      return tag;
    }
    CompoundTag copy = tag.copy();
    copy.remove("FluidName");
    copy.remove("Amount");
    copy.remove("Tag");
    CompoundTag fluid = upgradeFluid(tag);
    if (!fluid.isEmpty()) {
      copy.put("Fluid", fluid);
    }
    return copy;
  }


  /* Block entities */

  /**
   * Upgrades the item and fluid stacks in a Tinkers block entity tag saved with an older data version, in place.
   * Called while Minecraft upgrades the chunk holding it, which does not know Tinkers block entities.
   * @param blockEntity  Block entity tag
   * @param fromVersion  Data version of the chunk
   */
  public static void upgradeBlockEntity(CompoundTag blockEntity, int fromVersion) {
    upgradeContents(blockEntity, null, fromVersion);
  }

  /* Recipe outputs */

  private static final String POTION = "Potion";
  private static final String POTION_COLOR = "CustomPotionColor";

  /** Takes a potion stored the 1.20.1 way out of the NBT, or returns null if the NBT has none */
  @Nullable
  private static PotionContents takePotion(CompoundTag nbt) {
    String potionId = nbt.getStringOr(POTION, "");
    Optional<Integer> color = nbt.getInt(POTION_COLOR);
    if (potionId.isEmpty() && color.isEmpty()) {
      return null;
    }
    CompoundTag potion = new CompoundTag();
    if (!potionId.isEmpty()) {
      potion.putString("potion", potionId);
    }
    color.ifPresent(value -> potion.putInt("custom_color", value));
    nbt.remove(POTION);
    nbt.remove(POTION_COLOR);
    return PotionContents.CODEC.parse(NbtOps.INSTANCE, potion).resultOrPartial(error -> TConstruct.LOG.error("Invalid potion in recipe NBT: {}", error)).orElse(null);
  }

  /** Puts a potion into the NBT the 1.20.1 way. Custom effects are left out, no recipe output uses them. */
  private static void putPotion(CompoundTag nbt, PotionContents contents) {
    contents.potion().flatMap(Holder::unwrapKey).ifPresent(key -> nbt.putString(POTION, key.identifier().toString()));
    contents.customColor().ifPresent(color -> nbt.putInt(POTION_COLOR, color));
  }

  /**
   * Neo Mantle keeps the NBT of a fluid recipe output as custom data, and drops it for fluid tag outputs, so a potion written the
   * 1.20.1 way ({@code "nbt": {"Potion": "minecraft:leaping"}}) never became a potion. This moves it into the potion contents component.
   * @param stack  Stack loaded from recipe JSON or a recipe packet
   * @return  Stack with the potion moved, or the same stack if there is nothing to move
   */
  public static FluidStack potionFromRecipeNbt(FluidStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data == null) {
      return stack;
    }
    CompoundTag nbt = data.copyTag();
    PotionContents contents = takePotion(nbt);
    if (contents == null) {
      return stack;
    }
    FluidStack copy = stack.copy();
    copy.set(DataComponents.POTION_CONTENTS, contents);
    if (nbt.isEmpty()) {
      copy.remove(DataComponents.CUSTOM_DATA);
    } else {
      copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }
    return copy;
  }

  /** Applies recipe NBT to a fluid stack the way 1.20.1 did: a potion becomes potion contents, anything else custom data. For fluid tag outputs. */
  public static FluidStack withRecipeNbt(FluidStack stack, CompoundTag nbt) {
    if (stack.isEmpty() || nbt.isEmpty()) {
      return stack;
    }
    FluidStack copy = stack.copy();
    copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt.copy()));
    return potionFromRecipeNbt(copy);
  }

  /** Reverse of {@link #potionFromRecipeNbt(FluidStack)}: puts the potion into custom data, for Neo Mantle to write it to recipe packets */
  public static FluidStack potionToRecipeNbt(FluidStack stack) {
    PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
    if (contents == null) {
      return stack;
    }
    CompoundTag nbt = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    putPotion(nbt, contents);
    FluidStack copy = stack.copy();
    copy.remove(DataComponents.POTION_CONTENTS);
    copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    return copy;
  }

  /** Upgrades item and fluid stacks nested in the tag. Returns the same tag, changed in place, or a replacement. */
  private static Tag upgradeContents(Tag tag, @Nullable String key, int fromVersion) {
    if (tag instanceof CompoundTag compound) {
      if (isItem(compound)) {
        return upgradeItem(compound, fromVersion);
      }
      if (isLegacyFluid(compound)) {
        // tanks hold the fluid keys next to their own, bare fluid stacks hold nothing else
        return "tank".equals(key) || compound.keySet().stream().anyMatch(k -> !k.equals("FluidName") && !k.equals("Amount") && !k.equals("Tag"))
          ? upgradeTank(compound) : upgradeFluid(compound);
      }
      for (String child : compound.keySet().toArray(String[]::new)) {
        Tag value = compound.get(child);
        Tag upgraded = upgradeContents(value, child, fromVersion);
        if (upgraded != value) {
          compound.put(child, upgraded);
        }
      }
    } else if (tag instanceof ListTag list) {
      for (int i = 0; i < list.size(); i++) {
        Tag value = list.get(i);
        Tag upgraded = upgradeContents(value, null, fromVersion);
        if (upgraded != value) {
          list.set(i, upgraded);
        }
      }
    }
    return tag;
  }


  /* Tools */

  /** Checks if the compound holds tool data saved in the item tag by 1.20.1 */
  private static boolean hasToolKeys(CompoundTag tag) {
    return tag.contains(ToolStack.TAG_MATERIALS) || tag.contains(ToolStack.TAG_STATS) || tag.contains(ToolStack.TAG_MODIFIERS)
      || tag.contains(ToolStack.TAG_UPGRADES) || tag.contains(ToolStack.TAG_PERSISTENT_MOD_DATA);
  }

  /** Same as {@link #hasToolKeys(CompoundTag)} without copying the custom data */
  private static boolean hasToolKeys(CustomData data) {
    return data.contains(ToolStack.TAG_MATERIALS) || data.contains(ToolStack.TAG_STATS) || data.contains(ToolStack.TAG_MODIFIERS)
      || data.contains(ToolStack.TAG_UPGRADES) || data.contains(ToolStack.TAG_PERSISTENT_MOD_DATA);
  }

  /**
   * Gets tool data saved by 1.20.1, which the world upgrade left in {@code minecraft:custom_data} (with the damage moved to {@code minecraft:damage}).
   * @param holder  Stack or other component holder without tool data
   * @return  Tool data, or null if there is none
   */
  @Nullable
  public static CompoundTag legacyToolData(DataComponentGetter holder) {
    CustomData data = holder.get(DataComponents.CUSTOM_DATA);
    if (data == null || !hasToolKeys(data)) {
      return null;
    }
    CompoundTag custom = data.copyTag();
    if (!hasToolKeys(custom)) {
      return null;
    }
    CompoundTag tool = new CompoundTag();
    for (String key : custom.keySet()) {
      if (key.startsWith(TOOL_PREFIX)) {
        tool.put(key, custom.get(key).copy());
      }
    }
    Integer damage = holder.get(DataComponents.DAMAGE);
    if (damage != null && damage > 0) {
      tool.putInt(ToolStack.TAG_DAMAGE, damage);
    }
    return tool;
  }

  /** Removes tool data saved by 1.20.1 from {@code minecraft:custom_data} once the tool data component is written */
  public static void clearLegacyToolData(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data != null && hasToolKeys(data)) {
      CompoundTag custom = data.copyTag();
      custom.keySet().removeIf(key -> key.startsWith(TOOL_PREFIX));
      if (custom.isEmpty()) {
        stack.remove(DataComponents.CUSTOM_DATA);
      } else {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
      }
    }
  }

  /** Moves tool data saved by 1.20.1 into the tool data component on an item stack tag in the current format */
  private static void migrateToolTag(CompoundTag stack, int fromVersion) {
    CompoundTag components = stack.getCompoundOrEmpty("components");
    String toolKey = ToolDataComponents.TOOL_DATA.getId().toString();
    CompoundTag tool = components.getCompoundOrEmpty(toolKey);
    CompoundTag custom = components.getCompoundOrEmpty(CUSTOM_DATA);
    if (tool.isEmpty() && hasToolKeys(custom)) {
      for (String key : custom.keySet().toArray(String[]::new)) {
        if (key.startsWith(TOOL_PREFIX)) {
          tool.put(key, custom.remove(key));
        }
      }
      if (custom.isEmpty()) {
        components.remove(CUSTOM_DATA);
      }
      // damage stays in minecraft:damage, 26.3 tools mirror it there
      components.getInt("minecraft:damage").ifPresent(damage -> tool.putInt(ToolStack.TAG_DAMAGE, damage));
      components.put(toolKey, tool);
      stack.put("components", components);
    }
    if (!tool.isEmpty() && !tool.contains(TAG_ITEM_VERSION)) {
      upgradeToolContents(tool, fromVersion);
    }
  }

  /**
   * Upgrades item and fluid stacks stored in tool data (inventory modifiers, tanks, loaded ammo) to the current format, in place.
   * Stacks in the 1.20.1 format are recognized by their keys; the others are assumed to be saved by the version in {@link #TAG_ITEM_VERSION},
   * or by 1.21.1 if the tool has none. Does nothing if the tool already holds current stacks.
   * @param tool  Tool data
   * @return  True if anything was checked, false if the tool was already current
   */
  public static boolean upgradeToolContents(CompoundTag tool) {
    int version = tool.getIntOr(TAG_ITEM_VERSION, DATA_VERSION_1_21_1);
    if (version >= currentVersion()) {
      return false;
    }
    upgradeToolContents(tool, version);
    return true;
  }

  private static void upgradeToolContents(CompoundTag tool, int fromVersion) {
    for (String key : tool.keySet().toArray(String[]::new)) {
      if (key.startsWith(TOOL_PREFIX)) {
        Tag value = tool.get(key);
        Tag upgraded = upgradeContents(value, key, fromVersion);
        if (upgraded != value) {
          tool.put(key, upgraded);
        }
      }
    }
    tool.putInt(TAG_ITEM_VERSION, currentVersion());
  }
}
