package slimeknights.tconstruct.library.materials.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import slimeknights.tconstruct.TConstruct;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

/**
 * Reads material stats written for Tinkers' Construct 1.16 and 1.18.
 * <p>
 * Some 1.21.1 mods still ship their Tinkers' stats in that format (Allthemodium, Mystical Agradditions). Read as is, every
 * renamed key falls back to its default, so the head shows 1 mining speed, 1 attack and wood tier, and the handle multipliers
 * show as huge bonuses. The old format used camelCase keys, a numeric or named harvest tier, handle and grip multipliers where 1
 * meant unchanged (now a bonus where 0 means unchanged), and "extra" for what is now "binding".
 */
public final class LegacyMaterialStats {
  private LegacyMaterialStats() {}

  /** Stat type the old formats used for bindings */
  public static final ResourceLocation EXTRA = TConstruct.getResource("extra");
  private static final ResourceLocation BINDING = TConstruct.getResource("binding");
  private static final ResourceLocation HEAD = TConstruct.getResource("head");
  private static final ResourceLocation HANDLE = TConstruct.getResource("handle");
  private static final ResourceLocation GRIP = TConstruct.getResource("grip");
  private static final ResourceLocation LIMB = TConstruct.getResource("limb");

  /** Keys only the old formats use, per stat type */
  private static final Map<ResourceLocation, Set<String>> OLD_KEYS = Map.of(
    HEAD, Set.of("miningSpeed", "harvestTier", "harvestLevel", "attack"),
    HANDLE, Set.of("miningSpeed", "attackSpeed", "attackDamage"),
    GRIP, Set.of("meleeAttack"),
    LIMB, Set.of("drawSpeed"));
  /** Keys only the current format uses, per stat type */
  private static final Map<ResourceLocation, Set<String>> NEW_KEYS = Map.of(
    HEAD, Set.of("mining_speed", "mining_tier", "melee_attack"),
    HANDLE, Set.of("mining_speed", "melee_speed", "melee_damage"),
    GRIP, Set.of("melee_damage"),
    LIMB, Set.of("draw_speed"));

  /** Harvest levels of 1.16, before tiers had names */
  private static final String[] HARVEST_LEVELS = {"minecraft:wood", "minecraft:stone", "minecraft:iron", "minecraft:diamond", "minecraft:netherite"};

  /** Format of the stats of one type */
  private enum Format { OLD, NEW, EITHER }

  /**
   * Finds the format of the stats of one type. Any current key makes them current, so a current file with a stray old key
   * (Blood Smeltery's handle has attackSpeed next to melee_damage) keeps its values.
   */
  private static Format format(ResourceLocation type, JsonElement element) {
    Set<String> oldKeys = OLD_KEYS.get(type);
    if (oldKeys == null || !(element instanceof JsonObject json)) {
      return Format.EITHER;
    }
    for (String key : NEW_KEYS.get(type)) {
      if (json.has(key)) {
        return Format.NEW;
      }
    }
    for (String key : oldKeys) {
      if (json.has(key)) {
        return Format.OLD;
      }
    }
    return Format.EITHER;
  }

  /**
   * Converts one stats file from the old format.
   * Stats of one type with only old keys are converted. Stats with keys both formats share (a handle with just durability) are
   * converted only when another type in the same file is in the old format, as 1.35 durability means +35% in one format and +135% in the other.
   * @param stats  Stats in the file, by stat type
   * @return  Converted stats, or the same map if nothing in it was old
   */
  public static Map<ResourceLocation, JsonElement> upgrade(Map<ResourceLocation, JsonElement> stats) {
    boolean oldFile = false;
    boolean extra = false;
    for (Entry<ResourceLocation, JsonElement> entry : stats.entrySet()) {
      if (EXTRA.equals(entry.getKey())) {
        extra = true;
      } else if (format(entry.getKey(), entry.getValue()) == Format.OLD) {
        oldFile = true;
      }
    }
    if (!oldFile && !extra) {
      return stats;
    }
    Map<ResourceLocation, JsonElement> upgraded = new LinkedHashMap<>();
    for (Entry<ResourceLocation, JsonElement> entry : stats.entrySet()) {
      ResourceLocation type = entry.getKey();
      JsonElement value = entry.getValue();
      if (EXTRA.equals(type)) {
        // bindings have no stats any more (extra allowed a durability that never did anything), a binding entry in the same file wins
        upgraded.putIfAbsent(BINDING, value.isJsonNull() ? value : new JsonObject());
        continue;
      }
      Format format = format(type, value);
      if (format == Format.OLD || (format == Format.EITHER && oldFile && value instanceof JsonObject)) {
        value = convert(type, value.getAsJsonObject());
      }
      upgraded.put(type, value);
    }
    return upgraded;
  }

  /** Gets the current ID for a stat type of the old format */
  public static ResourceLocation upgradeId(ResourceLocation type) {
    return EXTRA.equals(type) ? BINDING : type;
  }

  /** Converts the stats of one type from the old format */
  private static JsonElement convert(ResourceLocation type, JsonObject old) {
    JsonObject json = old.deepCopy();
    if (HEAD.equals(type)) {
      rename(json, "miningSpeed", "mining_speed");
      rename(json, "attack", "melee_attack");
      rename(json, "harvestTier", "mining_tier");
      JsonElement level = json.remove("harvestLevel");
      if (level != null && !json.has("mining_tier") && level.isJsonPrimitive() && level.getAsJsonPrimitive().isNumber()) {
        int index = Math.max(0, Math.min(HARVEST_LEVELS.length - 1, level.getAsInt()));
        json.addProperty("mining_tier", HARVEST_LEVELS[index]);
      }
    } else if (HANDLE.equals(type)) {
      bonus(json, "durability", "durability");
      bonus(json, "miningSpeed", "mining_speed");
      bonus(json, "attackSpeed", "melee_speed");
      bonus(json, "attackDamage", "melee_damage");
    } else if (GRIP.equals(type)) {
      bonus(json, "durability", "durability");
      rename(json, "meleeAttack", "melee_damage");
    } else if (LIMB.equals(type)) {
      rename(json, "drawSpeed", "draw_speed");
    }
    return json;
  }

  /** Moves a value to its new key, unless the file already sets the new key */
  private static void rename(JsonObject json, String from, String to) {
    JsonElement value = json.remove(from);
    if (value != null && !json.has(to)) {
      json.add(to, value);
    }
  }

  /** Turns a multiplier (1 is unchanged) into a bonus (0 is unchanged), so 1.35 becomes +35% */
  private static void bonus(JsonObject json, String from, String to) {
    JsonElement value = json.remove(from);
    if (value == null || (!from.equals(to) && json.has(to))) {
      return;
    }
    if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
      // rounding keeps 1.35 from reading as 0.35000000000000009
      json.add(to, new JsonPrimitive(Math.round((value.getAsDouble() - 1) * 1_000_000) / 1_000_000d));
    } else {
      json.add(to, value);
    }
  }
}
