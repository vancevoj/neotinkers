package slimeknights.tconstruct.mixin;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.utils.LegacyData;

import javax.annotation.Nullable;

/**
 * Upgrades Tinkers block entities in chunks saved by an older version, see {@link LegacyData}.
 * <p>
 * Minecraft upgrades the item stacks in vanilla block entities when it upgrades a chunk, but it does not know Tinkers block entities, so
 * the item stacks in Tinkers chests, tables, melters, smelteries and alike would stay in the format of the version that saved them.
 * Runs right before Minecraft upgrades the chunk, while the chunk still says which version saved it.
 */
@Mixin(SimpleRegionStorage.class)
public abstract class SimpleRegionStorageMixin {
  @Shadow @Final private DataFixTypes dataFixType;

  @Inject(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;ILnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;", at = @At("HEAD"), require = 0)
  private void tconstruct$upgradeBlockEntities(CompoundTag chunkTag, int defaultVersion, @Nullable CompoundTag dataFixContextTag, int targetVersion, CallbackInfoReturnable<CompoundTag> cir) {
    if (dataFixType != DataFixTypes.CHUNK) {
      return;
    }
    int version = NbtUtils.getDataVersion(chunkTag, defaultVersion);
    if (version < 0 || version >= targetVersion || targetVersion != SharedConstants.getCurrentVersion().dataVersion().version()) {
      return;
    }
    for (Tag tag : chunkTag.getListOrEmpty("block_entities")) {
      if (tag instanceof CompoundTag blockEntity && blockEntity.getStringOr("id", "").startsWith(TConstruct.MOD_ID + ":")) {
        LegacyData.upgradeBlockEntity(blockEntity, version);
      }
    }
  }
}
