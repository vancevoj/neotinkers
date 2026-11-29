package neotinkers.legacy.forge.client.gui.overlay;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Forge's {@code VanillaGuiOverlay}: the vanilla HUD elements. {@link #id()} is the id of the NeoForge GUI layer that
 * draws the element in 1.21.1 ({@code VanillaGuiLayers}); Forge's separate camera overlays share NeoForge's single
 * {@code camera_overlays} layer, and the debug text and frame graph share {@code debug_overlay}.
 */
public enum VanillaGuiOverlay {
    VIGNETTE("camera_overlays"),
    SPYGLASS("camera_overlays"),
    HELMET("camera_overlays"),
    FROSTBITE("camera_overlays"),
    PORTAL("camera_overlays"),
    HOTBAR("hotbar"),
    CROSSHAIR("crosshair"),
    BOSS_EVENT_PROGRESS("boss_overlay"),
    PLAYER_HEALTH("player_health"),
    ARMOR_LEVEL("armor_level"),
    FOOD_LEVEL("food_level"),
    AIR_LEVEL("air_level"),
    MOUNT_HEALTH("vehicle_health"),
    JUMP_BAR("jump_meter"),
    EXPERIENCE_BAR("experience_bar"),
    ITEM_NAME("selected_item_name"),
    SLEEP_FADE("sleep_overlay"),
    POTION_ICONS("effects"),
    DEBUG_TEXT("debug_overlay"),
    FPS_GRAPH("debug_overlay"),
    RECORD_OVERLAY("overlay_message"),
    TITLE_TEXT("title"),
    SUBTITLES("subtitle_overlay"),
    SCOREBOARD("scoreboard_sidebar"),
    CHAT_PANEL("chat"),
    PLAYER_LIST("tab_list");

    private static final Map<ResourceLocation, ResourceLocation> BY_FORGE_ID = new HashMap<>();

    static {
        for (VanillaGuiOverlay overlay : values()) {
            BY_FORGE_ID.put(ResourceLocation.withDefaultNamespace(overlay.name().toLowerCase(Locale.ROOT)), overlay.id);
        }
    }

    private final ResourceLocation id;

    VanillaGuiOverlay(String layer) {
        this.id = ResourceLocation.withDefaultNamespace(layer);
    }

    public ResourceLocation id() {
        return id;
    }

    /** The NeoForge layer id for a Forge overlay id ({@code minecraft:item_name} and so on); other ids are returned as is. */
    public static ResourceLocation layerId(ResourceLocation forgeId) {
        return BY_FORGE_ID.getOrDefault(forgeId, forgeId);
    }

    /** Forge's {@code type()}: the named overlay; drawing goes through the NeoForge layer, so the overlay itself draws nothing */
    public NamedGuiOverlay type() {
        return new NamedGuiOverlay(id(), (gui, graphics, partialTick, width, height) -> {
        });
    }
}
