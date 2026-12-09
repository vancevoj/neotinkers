package neotinkers.legacy.compat.iceandfire;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.Optional;

/**
 * Ice and Fire on Minecraft 1.21.1 is Ice and Fire: Community Edition. It keeps the mod id and the content ids of
 * Alexthe666's Ice and Fire but has none of its code (its classes live under com.iafenvoy), so a Forge 1.20.1 addon's
 * Ice and Fire integration runs (the mod is loaded) and then calls classes that do not exist. The type rules point the
 * calls addons make at the classes in this package, which do the same thing through Community Edition's registry
 * entries: the Frozen effect, its particles and its sounds. Only reached from addon code that runs when Ice and Fire is
 * installed; everything is looked up by id, so nothing here breaks without it.
 */
public final class IceAndFireCE {
    static final String MODID = "iceandfire";

    private IceAndFireCE() {
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    /**
     * Ice and Fire's {@code FrozenData.setFrozen(target, ticks)}: Community Edition freezes with its Frozen effect, which
     * holds the entity in place in a block of ice, plays the freeze and thaw sounds and breaks out when it ends.
     */
    static void freeze(LivingEntity target, int ticks) {
        if (target == null || ticks <= 0 || target.level().isClientSide()) {
            // Ice and Fire freezes on the server and sends it to clients; Community Edition's effect does the same
            return;
        }
        frozenEffect().ifPresent(effect -> target.addEffect(new MobEffectInstance(effect, ticks)));
    }

    /** Whether the entity is frozen now, and for how many more ticks (0 when not frozen) */
    static int frozenTicks(LivingEntity target) {
        if (target == null) {
            return 0;
        }
        Optional<Holder.Reference<MobEffect>> effect = frozenEffect();
        if (effect.isEmpty()) {
            return 0;
        }
        MobEffectInstance instance = target.getEffect(effect.get());
        return instance == null ? 0 : Math.max(1, instance.getDuration());
    }

    private static Optional<Holder.Reference<MobEffect>> frozenEffect() {
        return BuiltInRegistries.MOB_EFFECT.getHolder(id("frozen"));
    }

    /**
     * One of Ice and Fire's sounds by its id ({@code iceandfire:amphithere_gust}). Community Edition registers them under
     * the same ids; a sound it dropped (the myrmex ones) plays nothing.
     */
    static SoundEvent sound(String path) {
        ResourceLocation id = id(path);
        return BuiltInRegistries.SOUND_EVENT.getOptional(id).orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
    }

    /**
     * Ice and Fire's {@code ClientProxy.spawnParticle}: a client particle in the client's level. Like Ice and Fire, a
     * dedicated server shows nothing (its {@code CommonProxy} did nothing there).
     */
    static void particle(EnumParticles particle, double x, double y, double z, double motionX, double motionY, double motionZ) {
        if (particle == null || particle.path == null || !FMLEnvironment.dist.isClient()) {
            return;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(id(particle.path));
        if (type instanceof ParticleOptions options) {
            ParticlesClient.add(options, x, y, z, motionX, motionY, motionZ);
        }
    }
}
