package neotinkers.legacy.mc;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Commands and level members whose 1.20.1 shape changed. */
public final class LegacyCommands {
    private LegacyCommands() {
    }

    /** 1.21.1 returns nothing; 1.20.1 callers that use the result get 1 (ran). */
    public static int performPrefixedCommand(Commands commands, CommandSourceStack source, String command) {
        commands.performPrefixedCommand(source, command);
        return 1;
    }

    public static ResourceKey<DimensionType> dimensionTypeId(Level level) {
        return level.dimensionTypeRegistration().unwrapKey().orElseThrow();
    }

    public static void gameEvent(Level level, GameEvent event, Vec3 pos, GameEvent.Context context) {
        level.gameEvent(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), pos, context);
    }

    public static void gameEvent(Level level, GameEvent event, BlockPos pos, GameEvent.Context context) {
        level.gameEvent(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), pos, context);
    }

    public static void gameEvent(Level level, Entity entity, GameEvent event, BlockPos pos) {
        level.gameEvent(entity, BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), pos);
    }

    public static void gameEvent(Level level, Entity entity, GameEvent event, Vec3 pos) {
        level.gameEvent(entity, BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), pos);
    }

    /* vibrations: game events are holders in 1.21.1 */

    public static GameEvent gameEventValue(net.minecraft.core.Holder<GameEvent> event) {
        return event.value();
    }

    public static int gameEventFrequency(GameEvent event) {
        return net.minecraft.world.level.gameevent.vibrations.VibrationSystem.getGameEventFrequency(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event));
    }

    public static net.minecraft.world.level.gameevent.vibrations.VibrationInfo vibrationInfo(GameEvent event, float distance, Vec3 pos, Entity entity) {
        return new net.minecraft.world.level.gameevent.vibrations.VibrationInfo(BuiltInRegistries.GAME_EVENT.wrapAsHolder(event), distance, pos, entity);
    }

    /** 1.20.1 {@code StringUtil.formatTickDuration(ticks)}: at 20 ticks per second */
    public static String formatTickDuration(int ticks) {
        return net.minecraft.util.StringUtil.formatTickDuration(ticks, 20.0F);
    }

    /**
     * {@code ItemParser.parseForItem(lookup, reader)}: 1.21.1 parses items (with components) through an item parser over the
     * registries.
     */
    public static net.minecraft.commands.arguments.item.ItemParser.ItemResult parseForItem(net.minecraft.core.HolderLookup<?> lookup,
                                                                                          com.mojang.brigadier.StringReader reader)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.core.HolderLookup.Provider registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
                net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        return new net.minecraft.commands.arguments.item.ItemParser(registries).parse(reader);
    }
}
