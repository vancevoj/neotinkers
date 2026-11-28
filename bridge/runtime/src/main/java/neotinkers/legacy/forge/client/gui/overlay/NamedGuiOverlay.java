package neotinkers.legacy.forge.client.gui.overlay;

import net.minecraft.resources.ResourceLocation;

/** Forge's {@code NamedGuiOverlay}: an overlay and its id, which is the id of the NeoForge GUI layer. */
public record NamedGuiOverlay(ResourceLocation id, IGuiOverlay overlay) {
}
