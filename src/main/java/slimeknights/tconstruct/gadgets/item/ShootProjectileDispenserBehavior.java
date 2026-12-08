package slimeknights.tconstruct.gadgets.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import slimeknights.tconstruct.library.utils.DispenseHelper;

/**
 * Entity type based projectile shooting dispenser behavior. Since 26.4 dispense behaviors are data driven, see {@link slimeknights.tconstruct.common.TinkerDispenseBehaviors}.
 * @param entity      Projectile entity, must be a throwable item projectile
 * @param power       Shooting power
 * @param inaccuracy  Shooting inaccuracy
 */
public record ShootProjectileDispenserBehavior(EntityType<?> entity, float power, float inaccuracy) implements DispenseBehavior {
  public static final MapCodec<ShootProjectileDispenserBehavior> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
    BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("entity").forGetter(ShootProjectileDispenserBehavior::entity),
    Codec.FLOAT.optionalFieldOf("power", 1.1f).forGetter(ShootProjectileDispenserBehavior::power),
    Codec.FLOAT.optionalFieldOf("inaccuracy", 6.0f).forGetter(ShootProjectileDispenserBehavior::inaccuracy)
  ).apply(inst, ShootProjectileDispenserBehavior::new));

  public ShootProjectileDispenserBehavior(EntityType<? extends ThrowableItemProjectile> entity) {
    this(entity, 1.1f, 6.0f);
  }

  @Override
  public DispenseResult execute(BlockSource source, ItemStack stack) {
    Level level = source.level();
    if (entity.create(level, EntitySpawnReason.DISPENSER) instanceof ThrowableItemProjectile projectile) {
      Position position = DispenserBlock.getDispensePosition(source);
      Direction direction = source.state().getValue(DispenserBlock.FACING);
      projectile.setPos(position.x(), position.y(), position.z());
      projectile.setItem(stack);
      projectile.shoot(direction.getStepX(), ((float)direction.getStepY() + 0.1F), direction.getStepZ(), power, inaccuracy);
      level.addFreshEntity(projectile);
      stack.shrink(1);
    }
    return DispenseResult.success(stack);
  }

  @Override
  public void playSuccessSound(BlockSource source) {
    DispenseHelper.playLaunchSound(source);
  }

  @Override
  public MapCodec<ShootProjectileDispenserBehavior> codec() {
    return CODEC;
  }
}
