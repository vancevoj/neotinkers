package neotinkers.legacy.forge.network;

import java.util.function.Supplier;

/**
 * Handler for Neo Tinkers' own packets that a 1.20.1 addon registered on its own channel with the 1.20.1 Mantle handler
 * ({@code IThreadsafePacket::handle}). Those packets are native NeoForge payloads in Neo Tinkers': the legacy channel
 * sends them natively and Neo Tinkers' handles them, so this handler never has work to do.
 */
public final class LegacyNativePackets {
    private LegacyNativePackets() {
    }

    public static void handle(Object packet, Supplier<?> context) {
    }
}
