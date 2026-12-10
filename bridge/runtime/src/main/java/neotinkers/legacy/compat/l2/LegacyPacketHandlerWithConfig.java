package neotinkers.legacy.compat.l2;

import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * L2 Library 2 (1.20.1) {@code PacketHandlerWithConfig}: the addon's packet channel. Addons that only send packets through it
 * (Tinkers Golem) need nothing else; data pack configs of L2 Library 3 are a separate system.
 */
public class LegacyPacketHandlerWithConfig extends LegacyPacketHandler {
    @SafeVarargs
    public LegacyPacketHandlerWithConfig(ResourceLocation name, int version, Function<LegacyPacketHandler, LoadedPacket<?>>... packets) {
        super(name, version, packets);
    }
}
