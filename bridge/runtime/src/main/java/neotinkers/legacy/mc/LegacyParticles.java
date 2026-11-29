package neotinkers.legacy.mc;

import com.mojang.brigadier.StringReader;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 1.20.1 particle types: a deserializer and a codec. 1.21.1 wants a map codec (from the 1.20.1 codec) and a network
 * codec, built here from the same codec through NBT, so the 1.20.1 deserializer is not needed.
 */
public final class LegacyParticles {
    private LegacyParticles() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static StreamCodec streamCodec(ParticleType type) {
        return ByteBufCodecs.fromCodecWithRegistries(type.codec().codec());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void writeToNetwork(ParticleOptions options, FriendlyByteBuf buf) {
        ((StreamCodec) options.getType().streamCodec()).encode(LegacyRecipes.registryBuf(buf), options);
    }

    public static String writeToString(ParticleOptions options) {
        return String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()));
    }

    /** A deserializer over the type's network codec (commands are not supported) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ParticleDeserializer getDeserializer(ParticleType type) {
        return new ParticleDeserializer() {
            @Override
            public ParticleOptions fromCommand(ParticleType t, StringReader reader) {
                throw new UnsupportedOperationException("1.20.1 particle commands are not supported");
            }

            @Override
            public ParticleOptions fromNetwork(ParticleType t, FriendlyByteBuf buf) {
                RegistryFriendlyByteBuf registryBuf = LegacyRecipes.registryBuf(buf);
                return (ParticleOptions) ((StreamCodec) t.streamCodec()).decode(registryBuf);
            }
        };
    }
}
