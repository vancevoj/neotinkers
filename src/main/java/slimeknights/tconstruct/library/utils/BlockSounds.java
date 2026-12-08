package slimeknights.tconstruct.library.utils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Optional;

/** Helpers for block sounds. Since 26.4 block sounds are data pack sound sets, and each sound in a set is optional. */
public final class BlockSounds {
  private BlockSounds() {}

  /** Plays the sound if the sound set has it */
  public static void play(Level level, @Nullable Entity except, BlockPos pos, Optional<Holder<SoundEvent>> sound, SoundSource source, float volume, float pitch) {
    sound.ifPresent(event -> level.playSound(except, pos, event.value(), source, volume, pitch));
  }

  /** Gets the sound event to play, preferring the override */
  @Nullable
  public static SoundEvent orElse(@Nullable SoundEvent override, Optional<Holder<SoundEvent>> sound) {
    if (override != null) {
      return override;
    }
    return sound.map(Holder::value).orElse(null);
  }
}
