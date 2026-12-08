package slimeknights.tconstruct.common.registration;

import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredHolder;
import slimeknights.mantle.registration.RegistrationHelper;
import slimeknights.mantle.registration.deferred.BlockDeferredRegister;
import slimeknights.tconstruct.common.registration.GeodeItemObject.BudSize;

import java.util.Map;
import java.util.function.UnaryOperator;

/** Additional methods in deferred register extension */
@SuppressWarnings("UnusedReturnValue")
public class BlockDeferredRegisterExtension extends BlockDeferredRegister {
  public BlockDeferredRegisterExtension(String modID) {
    super(modID);
  }

  /**
   * Registers a geode block
   * @param name         Geode name
   * @param color        Color of the geode
   * @param blockSound   Sound of the block and budding block
   * @param props        Operator applied to the item properties of the shard and every block item, called once per item
   * @return The geode block
   */
  public GeodeItemObject registerGeode(String name, MapColor color, ResourceKey<BlockSoundSet> blockSound, SoundEvent chimeSound, Map<BudSize,ResourceKey<BlockSoundSet>> clusterSounds, int baseLight, UnaryOperator<Item.Properties> props) {
    DeferredHolder<Item, Item> shard = itemRegister.register(name, id -> new Item(RegistrationHelper.itemProperties(id, props)));
    return new GeodeItemObject(shard, this, color, blockSound, chimeSound, clusterSounds, baseLight, props);
  }
}
