package neotinkers.legacy.compat.l2;

import com.tterrag.registrate.util.entry.RegistryEntry;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Modular Golems 2 (1.20.1) fields typed as Registrate entries that Modular Golems 3 (1.21.1) types as L2 Core simple entries:
 * reads give the Registrate entry the simple entry wraps, so 1.20.1 code calling {@code get()} or {@code getKey()} keeps working.
 */
public final class ModularGolemsFields {
    private static final Map<String, RegistryEntry<?, ?>> CACHE = new ConcurrentHashMap<>();

    private ModularGolemsFields() {
    }

    private static RegistryEntry<?, ?> entry(String owner, String field) {
        return CACHE.computeIfAbsent(owner + "." + field, k -> {
            try {
                Class<?> cls = Class.forName(owner, true, ModularGolemsFields.class.getClassLoader());
                Object simple = cls.getField(field).get(null);
                Method val = simple.getClass().getMethod("val");
                return (RegistryEntry<?, ?>) val.invoke(simple);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Modular Golems has no simple entry " + k, e);
            }
        });
    }

    private static RegistryEntry<?, ?> types(String field) {
        return entry("dev.xkmc.modulargolems.init.registrate.GolemTypes", field);
    }

    private static RegistryEntry<?, ?> items(String field) {
        return entry("dev.xkmc.modulargolems.init.registrate.GolemItems", field);
    }

    public static RegistryEntry<?, ?> dynamicReduction() {
        return types("DYNAMIC_REDUCTION");
    }

    public static RegistryEntry<?, ?> golemRegen() {
        return types("GOLEM_REGEN");
    }

    public static RegistryEntry<?, ?> golemSize() {
        return types("GOLEM_SIZE");
    }

    public static RegistryEntry<?, ?> statHealth() {
        return types("STAT_HEALTH");
    }

    public static RegistryEntry<?, ?> statAttack() {
        return types("STAT_ATTACK");
    }

    public static RegistryEntry<?, ?> statRegen() {
        return types("STAT_REGEN");
    }

    public static RegistryEntry<?, ?> statSweep() {
        return types("STAT_SWEEP");
    }

    public static RegistryEntry<?, ?> statArmor() {
        return types("STAT_ARMOR");
    }

    public static RegistryEntry<?, ?> statTough() {
        return types("STAT_TOUGH");
    }

    public static RegistryEntry<?, ?> statSpeed() {
        return types("STAT_SPEED");
    }

    public static RegistryEntry<?, ?> statJump() {
        return types("STAT_JUMP");
    }

    public static RegistryEntry<?, ?> statRange() {
        return types("STAT_RANGE");
    }

    public static RegistryEntry<?, ?> tabGolems() {
        return items("GOLEMS");
    }

    public static RegistryEntry<?, ?> tabItems() {
        return items("ITEMS");
    }

    public static RegistryEntry<?, ?> tabUpgrades() {
        return items("UPGRADES");
    }

    /** A Modular Golems 3 value field (an L2 value over a Registrate entry) as the Registrate entry, null when it has none */
    private static RegistryEntry<?, ?> value(String owner, String field) {
        return CACHE.computeIfAbsent(owner + "." + field, k -> {
            try {
                Object val = Class.forName(owner, true, ModularGolemsFields.class.getClassLoader()).getField(field).get(null);
                if (val.getClass().isRecord()) {
                    for (java.lang.reflect.RecordComponent c : val.getClass().getRecordComponents()) {
                        if (RegistryEntry.class.isAssignableFrom(c.getType())) {
                            return (RegistryEntry<?, ?>) c.getAccessor().invoke(val);
                        }
                    }
                }
                throw new IllegalStateException("Modular Golems value " + k + " has no Registrate entry");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Modular Golems has no value " + k, e);
            }
        });
    }

    /** {@code GolemModifiers.FIRE_IMMUNE} (read by Tinkers Golem's config data generator) */
    public static RegistryEntry<?, ?> fireImmune() {
        return value("dev.xkmc.modulargolems.init.registrate.GolemModifiers", "FIRE_IMMUNE");
    }
}
