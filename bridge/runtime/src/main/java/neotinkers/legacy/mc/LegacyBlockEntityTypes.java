package neotinkers.legacy.mc;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Extra blocks a block entity type accepts: blocks made by translated addons that use another mod's block entity (JSON
 * More's fluid tanks use Neo Tinkers' tank block entity). Added through NeoForge's BlockEntityTypeAddBlocksEvent, so the
 * type's block capabilities (fluid handlers for faucets, ducts and tank items) cover them too.
 */
public final class LegacyBlockEntityTypes {
    private static final Map<ResourceLocation, List<Block>> EXTRA = new ConcurrentHashMap<>();

    private LegacyBlockEntityTypes() {
    }

    public static void addValidBlock(ResourceLocation type, Block block) {
        EXTRA.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(block);
    }

    public static void onAddBlocks(BlockEntityTypeAddBlocksEvent event) {
        EXTRA.forEach((type, blocks) -> event.modify(ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, type), blocks.toArray(Block[]::new)));
    }
}
