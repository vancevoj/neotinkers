// Compile only stub of the Modular Golems 3 (1.21.1, xkmc, LGPL) dog golem; never packaged.
package dev.xkmc.modulargolems.content.entity.dog;

public abstract class DogGolemEntity extends net.minecraft.world.entity.LivingEntity {
    protected DogGolemEntity(net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.LivingEntity> type, net.minecraft.world.level.Level level) {
        super(type, level);
    }

    public net.minecraft.world.item.ItemStack getBodyArmorItem() {
        throw new AbstractMethodError();
    }
}
