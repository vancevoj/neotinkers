package neotinkers.legacy.mc.client;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;

import java.lang.reflect.Method;

/** Client effect members that changed shape. */
public final class LegacyClientEffects {
    private static volatile Method getMobEffect;

    private LegacyClientEffects() {
    }

    /**
     * 1.20.1 {@code MobEffectFogFunction.getMobEffect()} returned the effect, 1.21.1 its holder. The interface is package
     * private in 1.21.1, so it is reached reflectively.
     */
    public static MobEffect mobEffect(Object fog) {
        try {
            Method m = getMobEffect;
            if (m == null) {
                Class<?> itf = Class.forName("net.minecraft.client.renderer.FogRenderer$MobEffectFogFunction", false, fog.getClass().getClassLoader());
                m = itf.getDeclaredMethod("getMobEffect");
                m.setAccessible(true);
                getMobEffect = m;
            }
            return ((Holder<?>) m.invoke(fog)).value() instanceof MobEffect e ? e : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("cannot read the fog function's effect", e);
        }
    }
}
