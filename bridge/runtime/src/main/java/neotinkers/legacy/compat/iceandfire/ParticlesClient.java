package neotinkers.legacy.compat.iceandfire;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;

/** Client side of {@link IceAndFireCE#particle}; only loaded on a client. */
final class ParticlesClient {
    private ParticlesClient() {
    }

    static void add(ParticleOptions options, double x, double y, double z, double motionX, double motionY, double motionZ) {
        Minecraft mc = Minecraft.getInstance();
        Runnable spawn = () -> {
            ClientLevel level = mc.level;
            if (level != null) {
                level.addParticle(options, x, y, z, motionX, motionY, motionZ);
            }
        };
        // Ice and Fire spawned from whatever thread called it, the singleplayer server thread too; the particle engine
        // belongs to the render thread
        if (mc.isSameThread()) {
            spawn.run();
        } else {
            mc.execute(spawn);
        }
    }
}
