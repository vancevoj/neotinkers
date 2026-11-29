package neotinkers.legacy.mc;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;

/** Minecraft 1.20.1's {@code ParticleOptions.Deserializer}; 1.21.1 particle types use codecs instead. */
public interface ParticleDeserializer<T extends ParticleOptions> {
    T fromCommand(ParticleType<T> type, StringReader reader) throws CommandSyntaxException;

    T fromNetwork(ParticleType<T> type, FriendlyByteBuf buf);
}
