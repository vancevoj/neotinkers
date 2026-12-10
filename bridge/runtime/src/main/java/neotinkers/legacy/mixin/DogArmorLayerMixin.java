package neotinkers.legacy.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xkmc.modulargolems.content.entity.dog.DogGolemEntity;
import dev.xkmc.modulargolems.content.entity.dog.DogGolemModel;
import neotinkers.legacy.compat.l2.DogGolemArmorSpecialRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modular Golems 3 draws dog armor as a wolf armor texture; dog armor of 1.20.1 addons (Tinkers' tools made of several
 * materials) brings its own renderer, called here as Modular Golems 2 did. Only applies when Modular Golems is installed.
 */
@Pseudo
@Mixin(targets = "dev.xkmc.modulargolems.content.entity.dog.DogArmorLayer", remap = false)
public abstract class DogArmorLayerMixin {
    @Shadow
    @Final
    private DogGolemModel model;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILdev/xkmc/modulargolems/content/entity/dog/DogGolemEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void neotinkersLegacy$legacyDogArmor(PoseStack pose, MultiBufferSource buffer, int light, DogGolemEntity entity, float limbSwing, float limbSwingAmount,
                                                float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        ItemStack stack = entity.getBodyArmorItem();
        if (!stack.isEmpty() && stack.getItem() instanceof DogGolemArmorSpecialRenderer.ProviderItem provider) {
            DogGolemArmorSpecialRenderer renderer = provider.getSpecialRenderer().orElse(null);
            if (renderer != null) {
                @SuppressWarnings("unchecked")
                net.minecraft.client.renderer.entity.layers.RenderLayer<DogGolemEntity, DogGolemModel> layer =
                        (net.minecraft.client.renderer.entity.layers.RenderLayer<DogGolemEntity, DogGolemModel>) (Object) this;
                layer.getParentModel().copyPropertiesTo(model);
                model.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
                model.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
                renderer.render(entity, stack, pose, buffer, light, partialTick, model);
                ci.cancel();
            }
        }
    }
}
