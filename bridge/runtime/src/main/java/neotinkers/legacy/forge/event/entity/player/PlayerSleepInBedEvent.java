package neotinkers.legacy.forge.event.entity.player;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Optional;

/**
 * Forge's {@code PlayerSleepInBedEvent}: a player tries to sleep. NeoForge replaced it with {@code CanPlayerSleepEvent};
 * the runtime posts this from that one, and a problem a listener sets becomes the sleep problem, as on Forge.
 */
public class PlayerSleepInBedEvent extends PlayerEvent {
    private final BlockPos pos;
    private Player.BedSleepingProblem result;

    public PlayerSleepInBedEvent(Player player, BlockPos pos) {
        super(player);
        this.pos = pos;
    }

    public Player.BedSleepingProblem getResultStatus() {
        return result;
    }

    public void setResult(Player.BedSleepingProblem result) {
        this.result = result;
    }

    public BlockPos getPos() {
        return pos;
    }

    public Optional<BlockPos> getOptionalPos() {
        return Optional.ofNullable(pos);
    }
}
