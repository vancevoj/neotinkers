package neotinkers.legacy.forge.event;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.util.HashSet;
import java.util.Set;

/** Which mods are translated Forge 1.20.1 addons (the bridge writes a property into each one's metadata). */
public final class LegacyTabs {
    private static final String BRIDGE_PROPERTY = "neotinkers_bridge_source_sha256";
    private static volatile Set<String> legacyMods;

    private LegacyTabs() {
    }

    /** True when the stack's item belongs to a translated 1.20.1 addon */
    public static boolean isLegacyItem(ItemStack stack) {
        return legacyMods().contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    private static Set<String> legacyMods() {
        Set<String> mods = legacyMods;
        if (mods == null) {
            mods = new HashSet<>();
            for (IModInfo info : ModList.get().getMods()) {
                if (info.getModProperties().containsKey(BRIDGE_PROPERTY)) {
                    mods.add(info.getModId());
                }
            }
            legacyMods = mods;
        }
        return mods;
    }
}
