package neotinkers.legacy.compat.iceandfire;

/**
 * Ice and Fire's {@code com.github.alexthe666.iceandfire.CommonProxy} ({@link IceAndFire#PROXY}): its particle calls.
 * Ice and Fire swapped in a client proxy that drew them; this one draws them on a client and does nothing on a
 * dedicated server, the same as before.
 */
public class CommonProxy {
    public CommonProxy() {
    }

    public void spawnParticle(EnumParticles name, double x, double y, double z, double motionX, double motionY, double motionZ) {
        spawnParticle(name, x, y, z, motionX, motionY, motionZ, 1.0F);
    }

    public void spawnParticle(EnumParticles name, double x, double y, double z, double motionX, double motionY, double motionZ, float size) {
        IceAndFireCE.particle(name, x, y, z, motionX, motionY, motionZ);
    }
}
