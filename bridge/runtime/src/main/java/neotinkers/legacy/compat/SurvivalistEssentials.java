package neotinkers.legacy.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Survivalist Essentials changes between its 1.20.1 and 1.21.1 versions. Its 1.20.1 book class opened a Patchouli
 * book named by the addon that made it (TinkerSurvival's modpack book); the 1.21.1 class is Survivalist Essentials'
 * own Handbook book. Addon books are made here instead and open their Patchouli book the same way.
 */
public final class SurvivalistEssentials {
    private SurvivalistEssentials() {
    }

    /** {@code new SurvivalistEssentialsBook(properties, name, modId)} */
    public static Item book(Item.Properties properties, String name, String modId) {
        return new PatchouliBook(properties.stacksTo(1), ResourceLocation.fromNamespaceAndPath(modId, name));
    }

    /** A book item that opens a Patchouli book (when Patchouli is installed). */
    public static final class PatchouliBook extends Item {
        private final ResourceLocation book;

        public PatchouliBook(Item.Properties properties, ResourceLocation book) {
            super(properties);
            this.book = book;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server) {
                try {
                    Class<?> api = Class.forName("vazkii.patchouli.api.PatchouliAPI");
                    Object instance = api.getMethod("get").invoke(null);
                    instance.getClass().getMethod("openBookGUI", ServerPlayer.class, ResourceLocation.class).invoke(instance, server, book);
                } catch (ReflectiveOperationException | LinkageError e) {
                    // no Patchouli: the book does nothing, as on Forge without it
                    return InteractionResultHolder.pass(stack);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
    }
}
