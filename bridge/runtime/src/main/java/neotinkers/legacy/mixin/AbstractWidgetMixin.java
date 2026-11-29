package neotinkers.legacy.mixin;

import neotinkers.legacy.mc.client.LegacyWidgets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 widgets could override {@code render}; 1.21.1 made it final. Translated addons rename such an override
 * ({@code unfinal} rule) and it runs here in place of the game's body, as it did on Forge.
 */
@Mixin(value = AbstractWidget.class, remap = false)
public abstract class AbstractWidgetMixin {
    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (LegacyWidgets.renderLegacy((AbstractWidget) (Object) this, graphics, mouseX, mouseY, partialTick)) {
            ci.cancel();
        }
    }
}
