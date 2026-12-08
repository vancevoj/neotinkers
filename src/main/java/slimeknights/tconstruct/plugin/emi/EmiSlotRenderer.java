package slimeknights.tconstruct.plugin.emi;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.TooltipFlag;
import slimeknights.mantle.client.model.NBTKeyModel;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.tools.SlotType;
import slimeknights.tconstruct.library.tools.SlotType.SlotCount;
import slimeknights.tconstruct.tools.TinkerModifiers;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Modifier slot cost icon and tooltip for the EMI modifier recipes. Same as the JEI SlotIngredientRenderer.INPUT, which EMI
 * cannot use: it implements a JEI interface, so with EMI installed without JEI the whole EMI plugin failed to load.
 */
final class EmiSlotRenderer {
  private EmiSlotRenderer() {}

  private static final String KEY_SLOT = TConstruct.makeTranslationKey("jei", "modifiers.slot");
  private static final String KEY_SLOTS = TConstruct.makeTranslationKey("jei", "modifiers.slots");
  private static final List<Component> TEXT_FREE = List.of(TConstruct.makeTranslation("jei", "modifiers.free"));
  private static final String KEY_ID = TConstruct.makeTranslationKey("jei", "modifier_slot.id");

  /** Cache of sprite for each slot type */
  private static final Map<SlotType, TextureAtlasSprite> SLOT_SPRITES = new HashMap<>();
  /** Lookup for sprite for a slot type */
  private static final Function<SlotType, TextureAtlasSprite> SLOT_LOOKUP = slotType -> {
    Minecraft minecraft = Minecraft.getInstance();
    ModelManager modelManager = minecraft.getModelManager();
    BakedModel model = minecraft.getItemRenderer().getItemModelShaper().getItemModel(TinkerModifiers.creativeSlotItem.get());
    if (model != null && model.getOverrides() instanceof NBTKeyModel.Overrides overrides) {
      Material material = overrides.getTexture(slotType == null ? "slotless" : slotType.getName());
      return modelManager.getAtlas(material.atlasLocation()).getSprite(material.texture());
    }
    return modelManager.getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(MissingTextureAtlasSprite.getLocation());
  };

  /** Renders the required slots at 0,0 in a 24x16 area */
  static void render(GuiGraphics graphics, @Nullable SlotCount slots) {
    if (slots != null && slots.count() > 0) {
      String text = Integer.toString(slots.count());
      Font font = Minecraft.getInstance().font;
      graphics.drawString(font, text, 9 - font.width(text), 5, Color.GRAY.getRGB(), false);
    }
    graphics.blit(8, 0, 0, 16, 16, SLOT_SPRITES.computeIfAbsent(SlotCount.type(slots), SLOT_LOOKUP));
  }

  /** Tooltip naming the required slots */
  static List<Component> getTooltip(@Nullable SlotCount slots, TooltipFlag tooltipFlag) {
    if (slots != null) {
      int count = slots.count();
      if (count > 0) {
        SlotType type = slots.type();
        Component text = count == 1
          ? Component.translatable(KEY_SLOT, type.getDisplayName())
          : Component.translatable(KEY_SLOTS, count, type.getDisplayName());
        if (tooltipFlag.isAdvanced()) {
          return List.of(text, Component.translatable(KEY_ID, type.getName()).withStyle(ChatFormatting.DARK_GRAY));
        }
        return List.of(text);
      }
    }
    return TEXT_FREE;
  }

  /** Clears the sprite cache on EMI reload */
  private static final String KEY_INGREDIENT = TConstruct.makeTranslationKey("jei", "modifier_slot.ingredient");

  /** Draws just the slot type icon, used for slot stacks in the index */
  static void renderSprite(GuiGraphics graphics, @Nullable SlotType type, int x, int y) {
    graphics.blit(x, y, 0, 16, 16, SLOT_SPRITES.computeIfAbsent(type, SLOT_LOOKUP));
  }

  /** Tooltip for a slot type in the index, same as the JEI slot ingredient */
  static List<Component> getIngredientTooltip(SlotType type, TooltipFlag tooltipFlag) {
    Component text = Component.translatable(KEY_INGREDIENT, type.getDisplayName());
    if (tooltipFlag.isAdvanced()) {
      return List.of(text, Component.translatable(KEY_ID, type.getName()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return List.of(text);
  }

  static void clearCache() {
    SLOT_SPRITES.clear();
  }
}
