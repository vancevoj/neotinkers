package neotinkers.legacy.mc.client;

/**
 * 1.20.1's {@code net.minecraft.client.Timer}, which addons made their own of (Sakura Tinker keeps one for its time stop
 * effects). 1.21.1 replaced it with {@code DeltaTracker.Timer}, so legacy code gets this copy of the 1.20.1 class.
 */
public class LegacyTimer {
    public float partialTick;
    public float tickDelta;
    private long lastMs;
    private final float msPerTick;

    public LegacyTimer(float ticksPerSecond, long lastMs) {
        this.msPerTick = 1000.0F / ticksPerSecond;
        this.lastMs = lastMs;
    }

    /** advances to the given time (milliseconds); returns how many whole ticks passed */
    public int advanceTime(long gameTime) {
        this.tickDelta = (float) (gameTime - this.lastMs) / this.msPerTick;
        this.lastMs = gameTime;
        this.partialTick += this.tickDelta;
        int ticks = (int) this.partialTick;
        this.partialTick -= (float) ticks;
        return ticks;
    }
}
