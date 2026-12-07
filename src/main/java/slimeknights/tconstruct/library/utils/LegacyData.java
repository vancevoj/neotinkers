package slimeknights.tconstruct.library.utils;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Reads data saved by Tinkers' Construct on Minecraft 1.20.1 (Forge).
 * <p>
 * Minecraft upgrades the item stacks it knows about (player inventories, vanilla containers, entities), but item stacks and
 * Forge fluid stacks inside Tinkers block entities and inside tool data are Tinkers' own data, so nothing upgrades them:
 * <ul>
 *   <li>item stacks: {@code {id, Count:byte, tag:{...}}} became {@code {id, count:int, components:{...}}}</li>
 *   <li>fluid stacks: {@code {FluidName, Amount, Tag}} became {@code {id, amount, components}}, and tanks nest the fluid under {@code Fluid}</li>
 *   <li>tool data: was the whole item tag, Minecraft moves it to {@code minecraft:custom_data} while Neo Tinkers' reads {@code tconstruct:tool_data}</li>
 * </ul>
 * Item stacks go through Minecraft's own data fixer from the 1.20.1 data version, so vanilla item data (enchantments, names,
 * damage...) upgrades exactly as it would in a vanilla container.
 */
public final class LegacyData {
  private LegacyData() {}

  /** Data version of Minecraft 1.20.1 */
  public static final int DATA_VERSION_1_20_1 = 3465;
  private static final String TOOL_PREFIX = "tic_";
  private static final String ITEMS = "Items";

  /* Item stacks */

  /** Checks if the tag is an item stack in the 1.20.1 format */
  public static boolean isLegacyItem(@Nullable CompoundTag tag) {
    return tag != null && tag.contains("Count", Tag.TAG_ANY_NUMERIC) && !tag.contains("count") && tag.contains("id", Tag.TAG_STRING);
  }

  /** Upgrades a 1.20.1 item stack tag to the current format, keeping any extra keys such as {@code Slot}. Returns the tag itself if it is not legacy. */
  public static CompoundTag upgradeItem(CompoundTag tag) {
    if (!isLegacyItem(tag)) {
      return tag;
    }
    try {
      Tag fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag.copy()),
        DATA_VERSION_1_20_1, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
      if (fixed instanceof CompoundTag compound) {
        migrateToolTag(compound);
        return compound;
      }
    } catch (RuntimeException e) {
      TConstruct.LOG.error("Failed to upgrade item stack saved by Minecraft 1.20.1: {}", tag, e);
    }
    return tag;
  }

  /** Parses an item stack saved by any supported version */
  public static ItemStack parseItem(HolderLookup.Provider registries, CompoundTag tag) {
    return tag.contains("id") ? ItemStack.parseOptional(registries, upgradeItem(tag)) : ItemStack.EMPTY;
  }

  /** Returns a copy of the tag with every 1.20.1 item stack in the given list upgraded, or the tag itself if none is legacy. */
  public static CompoundTag upgradeItemList(CompoundTag tag, String key) {
    ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
    boolean legacy = false;
    for (int i = 0; i < list.size() && !legacy; i++) {
      legacy = isLegacyItem(list.getCompound(i));
    }
    if (!legacy) {
      return tag;
    }
    CompoundTag copy = tag.copy();
    ListTag upgraded = new ListTag();
    for (int i = 0; i < list.size(); i++) {
      upgraded.add(upgradeItem(list.getCompound(i)));
    }
    copy.put(key, upgraded);
    return copy;
  }

  /** Upgrades the standard {@code Items} inventory list */
  public static CompoundTag upgradeInventory(CompoundTag tag) {
    return upgradeItemList(tag, ITEMS);
  }


  /* Fluid stacks */

  /** Checks if the tag is a Forge 1.20.1 fluid stack */
  public static boolean isLegacyFluid(@Nullable CompoundTag tag) {
    return tag != null && tag.contains("FluidName", Tag.TAG_STRING);
  }

  /** Converts a Forge 1.20.1 fluid stack tag to the current fluid stack format. Returns the tag itself if it is not legacy. */
  public static CompoundTag upgradeFluid(CompoundTag tag) {
    if (!isLegacyFluid(tag)) {
      return tag;
    }
    int amount = tag.getInt("Amount");
    String name = tag.getString("FluidName");
    if (amount <= 0 || name.isEmpty() || "minecraft:empty".equals(name)) {
      return new CompoundTag();
    }
    CompoundTag fluid = new CompoundTag();
    fluid.putString("id", name);
    fluid.putInt("amount", amount);
    if (tag.contains("Tag", Tag.TAG_COMPOUND)) {
      CompoundTag data = tag.getCompound("Tag").copy();
      CompoundTag components = new CompoundTag();
      // potion fluids stored the potion like a potion item did
      if (data.contains("Potion", Tag.TAG_STRING) || data.contains("CustomPotionColor", Tag.TAG_ANY_NUMERIC)) {
        CompoundTag potion = new CompoundTag();
        if (data.contains("Potion", Tag.TAG_STRING)) {
          potion.putString("potion", data.getString("Potion"));
        }
        if (data.contains("CustomPotionColor", Tag.TAG_ANY_NUMERIC)) {
          potion.putInt("custom_color", data.getInt("CustomPotionColor"));
        }
        components.put("minecraft:potion_contents", potion);
        data.remove("Potion");
        data.remove("CustomPotionColor");
      }
      if (!data.isEmpty()) {
        components.put("minecraft:custom_data", data);
      }
      if (!components.isEmpty()) {
        fluid.put("components", components);
      }
    }
    return fluid;
  }

  /** Parses a fluid stack saved by any supported version */
  public static FluidStack parseFluid(HolderLookup.Provider registries, CompoundTag tag) {
    return FluidStack.parseOptional(registries, upgradeFluid(tag));
  }

  /**
   * Upgrades a tank tag for {@link net.neoforged.neoforge.fluids.capability.templates.FluidTank#readFromNBT}. Forge 1.20.1 tanks wrote the
   * fluid keys directly into the tank tag, current tanks nest them under {@code Fluid}. Returns the tag itself if it is not legacy.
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


  /* Tools */

  /** Checks if the custom data holds tool data saved by 1.20.1 */
  private static boolean hasLegacyToolData(CustomData data) {
    return data.contains(ToolStack.TAG_MATERIALS) || data.contains(ToolStack.TAG_STATS) || data.contains(ToolStack.TAG_MODIFIERS)
      || data.contains(ToolStack.TAG_UPGRADES) || data.contains(ToolStack.TAG_PERSISTENT_MOD_DATA);
  }

  /**
   * Moves tool data saved by 1.20.1 from {@code minecraft:custom_data} into {@code tconstruct:tool_data}. Minecraft's upgrade put the old
   * item tag there and moved {@code Damage} to {@code minecraft:damage}. Called whenever a tool stack loads, cheap when there is nothing to do.
   */
  public static void migrateToolStack(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data == null || stack.has(ToolDataComponents.TOOL_DATA) || !hasLegacyToolData(data)) {
      return;
    }
    CompoundTag custom = data.copyTag();
    CompoundTag tool = new CompoundTag();
    for (String key : custom.getAllKeys().toArray(String[]::new)) {
      if (key.startsWith(TOOL_PREFIX)) {
        tool.put(key, upgradeNested(custom.get(key)));
        custom.remove(key);
      }
    }
    // the upgrade moved Damage to the vanilla component, tools keep it in the tool data
    if (stack.getComponentsPatch().get(DataComponents.DAMAGE) != null) {
      Integer damage = stack.get(DataComponents.DAMAGE);
      if (damage != null) {
        tool.putInt(ToolStack.TAG_DAMAGE, damage);
      }
      Integer original = stack.getPrototype().get(DataComponents.DAMAGE);
      if (original != null) {
        stack.set(DataComponents.DAMAGE, original);
      } else {
        stack.remove(DataComponents.DAMAGE);
      }
    }
    if (custom.isEmpty()) {
      stack.remove(DataComponents.CUSTOM_DATA);
    } else {
      stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
    }
    stack.set(ToolDataComponents.TOOL_DATA, tool);
  }

  /**
   * Gets tool data saved in the 1.20.1 format from {@code minecraft:custom_data}, for stacks that got it without going through
   * {@link #migrateToolStack(ItemStack)} (components applied to an existing stack, such as JSON Things creative tab icons).
   * @param stack  Stack without tool data
   * @return  Tool data, or null if there is none
   */
  @Nullable
  public static CompoundTag legacyToolData(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data == null || !hasLegacyToolData(data)) {
      return null;
    }
    CompoundTag custom = data.copyTag();
    CompoundTag tool = new CompoundTag();
    for (String key : custom.getAllKeys()) {
      if (key.startsWith(TOOL_PREFIX)) {
        tool.put(key, upgradeNested(custom.get(key).copy()));
      }
    }
    if (custom.contains(ToolStack.TAG_DAMAGE, Tag.TAG_ANY_NUMERIC)) {
      tool.putInt(ToolStack.TAG_DAMAGE, custom.getInt(ToolStack.TAG_DAMAGE));
    }
    return tool;
  }

  /** Removes tool data in the 1.20.1 format from {@code minecraft:custom_data} once the tool data component is written */
  public static void clearLegacyToolData(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data != null && hasLegacyToolData(data)) {
      CompoundTag custom = data.copyTag();
      custom.getAllKeys().removeIf(key -> key.startsWith(TOOL_PREFIX));
      if (custom.isEmpty()) {
        stack.remove(DataComponents.CUSTOM_DATA);
      } else {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
      }
    }
  }

  /** Same as {@link #migrateToolStack(ItemStack)} on an item stack tag in the current format, so data at rest is fully upgraded. */
  private static void migrateToolTag(CompoundTag stack) {
    if (!stack.contains("components", Tag.TAG_COMPOUND)) {
      return;
    }
    CompoundTag components = stack.getCompound("components");
    String customKey = "minecraft:custom_data";
    String toolKey = ToolDataComponents.TOOL_DATA.getId().toString();
    if (!components.contains(customKey, Tag.TAG_COMPOUND) || components.contains(toolKey)) {
      return;
    }
    CompoundTag custom = components.getCompound(customKey);
    if (!(custom.contains(ToolStack.TAG_MATERIALS) || custom.contains(ToolStack.TAG_STATS) || custom.contains(ToolStack.TAG_MODIFIERS)
          || custom.contains(ToolStack.TAG_UPGRADES) || custom.contains(ToolStack.TAG_PERSISTENT_MOD_DATA))) {
      return;
    }
    CompoundTag tool = new CompoundTag();
    for (String key : custom.getAllKeys().toArray(String[]::new)) {
      if (key.startsWith(TOOL_PREFIX)) {
        tool.put(key, upgradeNested(custom.get(key)));
        custom.remove(key);
      }
    }
    if (components.contains("minecraft:damage", Tag.TAG_ANY_NUMERIC)) {
      tool.putInt(ToolStack.TAG_DAMAGE, components.getInt("minecraft:damage"));
      components.remove("minecraft:damage");
    }
    if (custom.isEmpty()) {
      components.remove(customKey);
    }
    components.put(toolKey, tool);
  }

  /* Recipe outputs */

  private static final String POTION = "Potion";
  private static final String POTION_COLOR = "CustomPotionColor";

  /** Takes a potion stored the 1.20.1 way out of the NBT, or returns null if the NBT has none */
  @Nullable
  private static PotionContents takePotion(CompoundTag nbt) {
    if (!nbt.contains(POTION, Tag.TAG_STRING) && !nbt.contains(POTION_COLOR, Tag.TAG_ANY_NUMERIC)) {
      return null;
    }
    Optional<Holder<Potion>> potion = Optional.empty();
    if (nbt.contains(POTION, Tag.TAG_STRING)) {
      ResourceLocation id = ResourceLocation.tryParse(nbt.getString(POTION));
      if (id != null) {
        potion = BuiltInRegistries.POTION.getHolder(id).map(holder -> holder);
      }
    }
    Optional<Integer> color = nbt.contains(POTION_COLOR, Tag.TAG_ANY_NUMERIC) ? Optional.of(nbt.getInt(POTION_COLOR)) : Optional.empty();
    nbt.remove(POTION);
    nbt.remove(POTION_COLOR);
    return new PotionContents(potion, color, List.of());
  }

  /** Puts a potion into the NBT the 1.20.1 way. Custom effects are left out, no recipe output uses them. */
  private static void putPotion(CompoundTag nbt, PotionContents contents) {
    contents.potion().flatMap(Holder::unwrapKey).ifPresent(key -> nbt.putString(POTION, key.location().toString()));
    contents.customColor().ifPresent(color -> nbt.putInt(POTION_COLOR, color));
  }

  /**
   * Neo Mantle's recipe loaders on 1.21.1 keep all NBT of an item output as custom data, so a potion written the 1.20.1 way
   * ({@code "nbt": {"Potion": "minecraft:water"}}) never became a potion. This moves it into the potion contents component.
   * @param stack  Stack loaded from recipe JSON or a recipe packet
   * @return  Stack with the potion moved, or the same stack if there is nothing to move
   */
  public static ItemStack potionFromRecipeNbt(ItemStack stack) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data == null || !stack.has(DataComponents.POTION_CONTENTS)) {
      return stack;
    }
    CompoundTag nbt = data.copyTag();
    PotionContents contents = takePotion(nbt);
    if (contents == null) {
      return stack;
    }
    ItemStack copy = stack.copy();
    copy.set(DataComponents.POTION_CONTENTS, contents);
    if (nbt.isEmpty()) {
      copy.remove(DataComponents.CUSTOM_DATA);
    } else {
      copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }
    return copy;
  }

  /**
   * Reverse of {@link #potionFromRecipeNbt(ItemStack)}: puts a set potion into the custom data NBT, for Neo Mantle to write it to JSON
   * and recipe packets in the 1.20.1 format.
   * @param stack  Stack with potion contents
   * @return  Stack with the potion in custom data, or the same stack if it has no potion set
   */
  public static ItemStack potionToRecipeNbt(ItemStack stack) {
    Optional<? extends PotionContents> patched = stack.getComponentsPatch().get(DataComponents.POTION_CONTENTS);
    // null means the patch does not touch the component
    if (patched == null || patched.isEmpty()) {
      return stack;
    }
    CompoundTag nbt = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    putPotion(nbt, patched.get());
    ItemStack copy = new ItemStack(stack.getItemHolder(), stack.getCount(), stack.getComponentsPatch().forget(type -> type == DataComponents.POTION_CONTENTS));
    copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    return copy;
  }

  /** Same as {@link #potionFromRecipeNbt(ItemStack)} for a fluid stack */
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

  /**
   * Applies recipe NBT to a fluid stack the way 1.20.1 did: a potion becomes potion contents, anything else custom data.
   * Used for fluid tag outputs, whose NBT Neo Mantle drops.
   */
  public static FluidStack withRecipeNbt(FluidStack stack, CompoundTag nbt) {
    if (stack.isEmpty() || nbt.isEmpty()) {
      return stack;
    }
    FluidStack copy = stack.copy();
    copy.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt.copy()));
    return potionFromRecipeNbt(copy);
  }

  /** Same as {@link #potionToRecipeNbt(ItemStack)} for a fluid stack */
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

  /** Upgrades item and fluid stacks nested in tool data (inventory modifiers, tanks, loaded ammo...). Returns the same tag, changed in place, or a replacement. */
  private static Tag upgradeNested(@Nullable Tag tag) {
    if (tag instanceof CompoundTag compound) {
      if (isLegacyItem(compound)) {
        return upgradeItem(compound);
      }
      if (isLegacyFluid(compound)) {
        return upgradeFluid(compound);
      }
      for (String key : compound.getAllKeys().toArray(String[]::new)) {
        Tag child = compound.get(key);
        Tag upgraded = upgradeNested(child);
        if (upgraded != child) {
          compound.put(key, upgraded);
        }
      }
    } else if (tag instanceof ListTag list) {
      for (int i = 0; i < list.size(); i++) {
        Tag child = list.get(i);
        Tag upgraded = upgradeNested(child);
        if (upgraded != child) {
          list.set(i, upgraded);
        }
      }
    }
    return tag;
  }
}
