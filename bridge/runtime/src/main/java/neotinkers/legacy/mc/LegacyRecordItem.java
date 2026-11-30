package neotinkers.legacy.mc;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

/**
 * Minecraft 1.20.1's {@code RecordItem} (a music disc). 1.21.1 discs play a jukebox song, a data pack entry: the runtime
 * makes one for each legacy disc from its sound, length and comparator output ({@link LegacyJukeboxSongs}) and gives the
 * disc the jukebox component, so it plays, shows its song and drives comparators as on 1.20.1.
 */
public class LegacyRecordItem extends Item {
    private final int analogOutput;
    private final Supplier<SoundEvent> sound;
    private final int lengthInTicks;

    /** Forge 1.20.1 */
    public LegacyRecordItem(int comparatorValue, Supplier<SoundEvent> soundSupplier, Item.Properties properties, int lengthInTicks) {
        super(properties);
        this.analogOutput = comparatorValue;
        this.sound = soundSupplier;
        this.lengthInTicks = lengthInTicks;
        LegacyJukeboxSongs.add(this);
    }

    /** vanilla 1.20.1 */
    public LegacyRecordItem(int comparatorValue, SoundEvent sound, Item.Properties properties, int lengthInSeconds) {
        this(comparatorValue, () -> sound, properties, lengthInSeconds * 20);
    }

    public int getAnalogOutput() {
        return analogOutput;
    }

    public SoundEvent getSound() {
        return sound.get();
    }

    public int getLengthInTicks() {
        return lengthInTicks;
    }

    public MutableComponent getDisplayName() {
        return Component.translatable(getDescriptionId() + ".desc");
    }
}
