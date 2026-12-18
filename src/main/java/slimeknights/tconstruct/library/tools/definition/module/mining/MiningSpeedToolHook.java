package slimeknights.tconstruct.library.tools.definition.module.mining;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import slimeknights.tconstruct.library.tools.definition.module.ToolHooks;
import slimeknights.tconstruct.library.tools.helper.ModifierUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ToolDataComponents;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.stat.ToolStats;

import java.util.Collection;

/** Hook for changing the mining speed beyond effectiveness and tier. */
public interface MiningSpeedToolHook {
  /** Sword digging ability. NeoForge removed {@code ItemAbilities.SWORD_DIG} in 26.3, abilities are interned by name */
  ItemAbility SWORD_DIG = ItemAbility.get("sword_dig");

  /** Updates the mining speed for the tool against the given state */
  float modifyDestroySpeed(IToolStackView tool, BlockState state, float speed);

  /** Gets the mining speed for the tool against the given state */
  static float getDestroySpeed(ItemStack tool, BlockState state) {
    if (!tool.has(ToolDataComponents.TOOL_DATA.get())) {
      return 1;
    }
    return getDestroySpeed(ToolStack.from(tool), state);
  }

  /** Gets the mining speed for the tool against the given state */
  static float getDestroySpeed(IToolStackView tool, BlockState state) {
    if (tool.isBroken()) {
      return 0.3f;
    }
    // 1.21.2 replaced the bamboo check for sword digging with a sword tool rule: blocks in sword_instantly_mines break instantly,
    // so tools that can sword dig (swords, cleavers...) keep instamining bamboo like in 1.20.1
    if (state.is(BlockTags.SWORD_INSTANTLY_MINES) && ModifierUtil.canPerformAction(tool, SWORD_DIG)) {
      return Float.MAX_VALUE;
    }
    float speed = IsEffectiveToolHook.isEffective(tool, state) ? tool.getStats().get(ToolStats.MINING_SPEED) : 1;
    return Math.max(1, tool.getHook(ToolHooks.MINING_SPEED).modifyDestroySpeed(tool, state, speed));
  }

  /** Merger that runs each hook after the previous */
  record ComposeMerger(Collection<MiningSpeedToolHook> hooks) implements MiningSpeedToolHook {
    @Override
    public float modifyDestroySpeed(IToolStackView tool, BlockState state, float speed) {
      for (MiningSpeedToolHook hook : hooks) {
        speed = hook.modifyDestroySpeed(tool, state, speed);
      }
      return speed;
    }
  }
}
