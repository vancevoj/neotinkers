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
    }
}
