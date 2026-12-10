package neotinkers.legacy;

import neotinkers.legacy.forge.LegacyForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The legacy runtime mod. Added by the Neo Tinkers' addon bridge only when a translated Forge 1.20.1 code addon is
 * loaded; translated addon code calls into the classes of this mod.
 */
@Mod(LegacyRuntime.MOD_ID)
public final class LegacyRuntime {
    public static final String MOD_ID = "neotinkers_legacy";
    public static final Logger LOG = LoggerFactory.getLogger("NeoTinkersLegacy");

    public LegacyRuntime(IEventBus modBus) {
        LOG.info("Neo Tinkers' legacy runtime loaded (Forge 1.20.1 addon support, experimental)");
        LegacyForge.init(modBus);
        // JSON More 1.20.1's Tinkers and Mantle parts (fluid tanks, copper cans, books, material stat types) for 1.20.1
        // JSON Things addons; JSON More 1.21.1 dropped them. Only when JSON Things is installed (the class names it).
        modBus.addListener(neotinkers.legacy.mc.LegacyBlockEntityTypes::onAddBlocks);
        neotinkers.legacy.mc.LegacyJukeboxSongs.init(modBus);
        neotinkers.legacy.compat.CuriosLegacySlots.init(modBus);
        neotinkers.legacy.forge.common.crafting.LegacyIngredients.init(modBus);
        // Epic Fight 20.x addons on Epic Fight 21.17 (skills, weapon presets, item capabilities, renderer and texture events)
        if (net.neoforged.fml.ModList.get().isLoaded("epicfight")) {
            neotinkers.legacy.compat.epicfight.EpicFightLegacy.init(modBus);
        }
        // L2 Library 2 entity capabilities of 1.20.1 addons are L2 Core 3 attachments (Tinkers Golem)
        if (net.neoforged.fml.ModList.get().isLoaded("l2core")) {
            neotinkers.legacy.compat.l2.L2Capabilities.init(modBus);
        }
        // golem types of 1.20.1 addons get equipment slots, their dog armor goes on dog golems (Modular Golems 3 rules)
        if (net.neoforged.fml.ModList.get().isLoaded("modulargolems")) {
            neotinkers.legacy.compat.l2.LegacyGolems.init();
        }
        if (net.neoforged.fml.ModList.get().isLoaded("jsonthings")) {
            neotinkers.legacy.compat.jsonmore.JsonMoreTinkers.init(modBus);
        }
    }
}
