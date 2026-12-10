package neotinkers.legacy.compat.l2;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xkmc.modulargolems.content.entity.dog.DogGolemEntity;
import dev.xkmc.modulargolems.content.entity.dog.DogGolemModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Modular Golems 2 (1.20.1) dog armor renderer of an armor item. Modular Golems 3 only draws wolf armor textures; the runtime
 * calls these renderers from its dog armor layer, as Modular Golems 2 did.
 */
public interface DogGolemArmorSpecialRenderer {
    void render(DogGolemEntity entity, ItemStack stack, PoseStack pose, MultiBufferSource buffer, int light, float partialTick, DogGolemModel model);

    /** An armor item with its own dog armor renderer */
    interface ProviderItem {
        Optional<DogGolemArmorSpecialRenderer> getSpecialRenderer();
    }
}
