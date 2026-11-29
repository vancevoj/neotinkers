package neotinkers.legacy.mc;

import neotinkers.legacy.LegacyRuntime;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Rarity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/** 1.20.1 {@code Rarity.create}: hands out one of the spare rarities with the requested style. */
public final class LegacyRarities {
    private static final Map<String, Rarity> CREATED = new ConcurrentHashMap<>();
    private static int next;

    private LegacyRarities() {
    }

    public static synchronized Rarity create(String name, UnaryOperator<Style> style) {
        Rarity existing = CREATED.get(name);
        if (existing != null) {
            return existing;
        }
        if (next >= LegacyRarityProxies.COUNT) {
            LegacyRuntime.LOG.warn("No spare rarity left for {}; it shows as epic", name);
            return Rarity.EPIC;
        }
        int i = next++;
        LegacyRarityProxies.SLOTS[i].delegate = style;
        Rarity rarity = Enum.valueOf(Rarity.class, "NEOTINKERS_LEGACY_RARITY_" + i);
        CREATED.put(name, rarity);
        return rarity;
    }

    public static Rarity create(String name, ChatFormatting color) {
        return create(name, style -> style.applyFormat(color));
    }
}
