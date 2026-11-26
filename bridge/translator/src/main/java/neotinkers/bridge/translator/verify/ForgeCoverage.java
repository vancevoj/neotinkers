package neotinkers.bridge.translator.verify;

import neotinkers.bridge.translator.util.Names;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How a Forge 1.20.1 reference would be served by the planned Forge emulation (plan section 3 and phases P3/P5).
 * <ul>
 *   <li>{@link Level#RENAME}: NeoForge has a counterpart class with the same member once Forge types are swapped
 *       for NeoForge types (mechanical remap).</li>
 *   <li>{@link Level#EMULATION_P3}: needs shim code from the P3 runtime library (registration, events, config,
 *       networking, tick events, FML entry points).</li>
 *   <li>{@link Level#EMULATION_P5}: capabilities and {@code LazyOptional}, the P5 stretch work.</li>
 *   <li>{@link Level#UNPLANNED}: no counterpart and not in any planned emulation group.</li>
 * </ul>
 * The rename table is the survey's ({@code analyze.py FORGE_RENAMES}); counterparts are looked up in the target.
 */
public final class ForgeCoverage {
    public enum Level { RENAME, EMULATION_P3, EMULATION_P5, UNPLANNED }

    private static final Map<String, String> RENAMES = new LinkedHashMap<>();

    static {
        RENAMES.put("net/minecraftforge/common/ForgeConfigSpec", "net/neoforged/neoforge/common/ModConfigSpec");
        RENAMES.put("net/minecraftforge/common/MinecraftForge", "net/neoforged/neoforge/common/NeoForge");
        RENAMES.put("net/minecraftforge/registries/RegistryObject", "net/neoforged/neoforge/registries/DeferredHolder");
        RENAMES.put("net/minecraftforge/registries/ForgeRegistries", "net/minecraft/core/registries/BuiltInRegistries");
        RENAMES.put("net/minecraftforge/registries/IForgeRegistry", "net/minecraft/core/Registry");
        RENAMES.put("net/minecraftforge/common/ToolActions", "net/neoforged/neoforge/common/ItemAbilities");
        RENAMES.put("net/minecraftforge/common/ToolAction", "net/neoforged/neoforge/common/ItemAbility");
        RENAMES.put("net/minecraftforge/api/distmarker/", "net/neoforged/api/distmarker/");
        RENAMES.put("net/minecraftforge/eventbus/api/", "net/neoforged/bus/api/");
        RENAMES.put("net/minecraftforge/fml/common/Mod$EventBusSubscriber", "net/neoforged/fml/common/EventBusSubscriber");
        RENAMES.put("net/minecraftforge/fml/", "net/neoforged/fml/");
        RENAMES.put("net/minecraftforge/common/ForgeHooks", "net/neoforged/neoforge/common/CommonHooks");
        RENAMES.put("net/minecraftforge/client/ForgeHooksClient", "net/neoforged/neoforge/client/ClientHooks");
        RENAMES.put("net/minecraftforge/common/ForgeMod", "net/neoforged/neoforge/common/NeoForgeMod");
        RENAMES.put("net/minecraftforge/common/extensions/IForgeItem", "net/neoforged/neoforge/common/extensions/IItemExtension");
        RENAMES.put("net/minecraftforge/common/extensions/IForgeItemStack", "net/neoforged/neoforge/common/extensions/IItemStackExtension");
        RENAMES.put("net/minecraftforge/common/extensions/IForgeBlock", "net/neoforged/neoforge/common/extensions/IBlockExtension");
        RENAMES.put("net/minecraftforge/common/extensions/IForgeEntity", "net/neoforged/neoforge/common/extensions/IEntityExtension");
        RENAMES.put("net/minecraftforge/common/extensions/IForgeLivingEntity", "net/neoforged/neoforge/common/extensions/ILivingEntityExtension");
        RENAMES.put("net/minecraftforge/common/extensions/IForgePlayer", "net/neoforged/neoforge/common/extensions/IPlayerExtension");
        RENAMES.put("net/minecraftforge/event/entity/living/LivingHurtEvent", "net/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent");
        RENAMES.put("net/minecraftforge/event/entity/living/LivingAttackEvent", "net/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent");
        RENAMES.put("net/minecraftforge/event/entity/living/LivingDamageEvent", "net/neoforged/neoforge/event/entity/living/LivingDamageEvent$Pre");
        RENAMES.put("net/minecraftforge/", "net/neoforged/neoforge/");
    }

    /** Capability era APIs: planned for P5 only. Checked before the P3 groups. */
    private static final List<String> P5 = List.of(
            "net/minecraftforge/common/capabilities/", "net/minecraftforge/common/util/LazyOptional",
            "net/minecraftforge/common/util/NonNullSupplier", "net/minecraftforge/common/util/NonNullConsumer",
            "net/minecraftforge/common/util/NonNullFunction", "net/minecraftforge/event/AttachCapabilitiesEvent",
            "net/minecraftforge/common/util/INBTSerializable", "net/minecraftforge/items/", "net/minecraftforge/fluids/capability/",
            "net/minecraftforge/energy/");
    /** The P3 runtime library: registration, events, config, networking, tick events, FML entry points. */
    private static final List<String> P3 = List.of(
            "net/minecraftforge/fml/", "net/minecraftforge/eventbus/", "net/minecraftforge/registries/",
            "net/minecraftforge/common/ForgeConfigSpec", "net/minecraftforge/network/", "net/minecraftforge/event/",
            "net/minecraftforge/common/MinecraftForge", "net/minecraftforge/api/distmarker/", "net/minecraftforge/data/event/",
            "net/minecraftforge/client/event/", "net/minecraftforge/common/data/", "net/minecraftforge/client/model/generators/");

    private final TargetClasspath target;
    private final Map<String, Optional<String>> counterparts = new ConcurrentHashMap<>();

    public ForgeCoverage(TargetClasspath target) {
        this.target = target;
    }

    /** Best NeoForge (or vanilla) counterpart of a Forge class present in the target, if any. */
    public String counterpart(String forgeClass) {
        return counterparts.computeIfAbsent(forgeClass, this::findCounterpart).orElse(null);
    }

    private Optional<String> findCounterpart(String c) {
        for (Map.Entry<String, String> e : RENAMES.entrySet()) {
            String k = e.getKey();
            boolean match = c.equals(k) || (k.endsWith("/") && c.startsWith(k)) || (!k.endsWith("/") && c.startsWith(k + "$"));
            if (match) {
                String cand = e.getValue() + c.substring(k.length());
                if (target.contains(cand)) {
                    return Optional.of(cand);
                }
            }
        }
        String simple = Names.simpleName(c);
        SortedSet<String> neo = target.classNamesWithPrefix("net/neoforged/");
        if (simple.contains("$")) {
            String outer = simple.substring(0, simple.indexOf('$'));
            for (String n : neo) {
                if (Names.simpleName(n).equals(outer)) {
                    String cand = Names.packageOf(n) + "/" + simple;
                    if (target.contains(cand)) {
                        return Optional.of(cand);
                    }
                }
            }
            return Optional.empty();
        }
        for (String n : neo) {
            if (Names.simpleName(n).equals(simple)) {
                return Optional.of(n);
            }
        }
        return Optional.empty();
    }

    /** Planned emulation group of a Forge class, ignoring counterparts. */
    public static Level group(String forgeClass) {
        for (String p : P5) {
            if (forgeClass.startsWith(p)) {
                return Level.EMULATION_P5;
            }
        }
        for (String p : P3) {
            if (forgeClass.startsWith(p)) {
                return Level.EMULATION_P3;
            }
        }
        return Level.UNPLANNED;
    }

    /** Coverage of a Forge class reference. */
    public Level classLevel(String forgeClass) {
        Level g = group(forgeClass);
        if (g == Level.EMULATION_P5) {
            return g;
        }
        return counterpart(forgeClass) != null ? Level.RENAME : g;
    }

    /**
     * Coverage of a member reference on a Forge owner, or of a member whose descriptor mentions Forge types.
     *
     * @param owner    the class the reference points at (Forge, Minecraft or Tinkers)
     * @param resolver resolver over the target, for member lookup in the counterpart hierarchy
     */
    public Level memberLevel(String owner, String name, String desc, boolean method, Resolver resolver) {
        String inTarget = owner.startsWith("net/minecraftforge/") ? counterpart(owner) : owner;
        if (inTarget != null) {
            String nd = Names.normalizeLoaderTypes(desc);
            for (String d : resolver.descriptorsNamed(inTarget, name, method)) {
                if (Names.normalizeLoaderTypes(d).equals(nd)) {
                    return Level.RENAME;
                }
            }
        }
        if (!owner.startsWith("net/minecraftforge/")) {
            return Level.UNPLANNED;
        }
        return group(owner);
    }
}
