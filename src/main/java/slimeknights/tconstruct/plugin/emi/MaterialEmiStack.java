package slimeknights.tconstruct.plugin.emi;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiStackSerializer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.client.materials.MaterialTooltipCache;
import slimeknights.tconstruct.library.materials.MaterialRegistry;
import slimeknights.tconstruct.library.materials.definition.IMaterial;
import slimeknights.tconstruct.library.materials.definition.MaterialId;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.tools.TinkerToolParts;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A material as an EMI stack, the EMI version of the JEI material ingredient. Like in JEI it is not in the index, it is
 * the output of the material recipes and an input of part builder and composite recipes, so clicking a material name
 * shows what makes it and what uses it. Compares by material ID, ignoring the variant like JEI recipe lookups.
 */
public class MaterialEmiStack extends EmiStack {
  private static final String KEY_MATERIAL = "jei.tconstruct.material_ingredient";
  /** Repair kits used as icons, same as the JEI material icon */
  private static final Map<MaterialVariantId,ItemStack> ICONS = new ConcurrentHashMap<>();

  private final MaterialVariant material;

  public MaterialEmiStack(MaterialVariant material) {
    this.material = material;
  }

  /** Gets the material */
  public MaterialVariant getMaterial() {
    return material;
  }

  /** Clears the icon cache on reload */
  static void clearCache() {
    ICONS.clear();
  }

  @Override
  public EmiStack copy() {
    MaterialEmiStack copy = new MaterialEmiStack(material);
    copy.setAmount(getAmount());
    copy.setChance(getChance());
    copy.setRemainder(getRemainder().copy());
    return copy;
  }

  @Override
  public boolean isEmpty() {
    return false;
  }

  @Override
  public DataComponentPatch getComponentChanges() {
    return DataComponentPatch.EMPTY;
  }

  @Override
  public Object getKey() {
    return new Key(material.getId());
  }

  @Override
  public ResourceLocation getId() {
    return material.getId();
  }

  @Override
  public Component getName() {
    return MaterialTooltipCache.getDisplayName(material.getVariant());
  }

  /** Tooltip lines for the material name, same as the JEI material title */
  public List<Component> getTitleTooltip() {
    List<Component> list = new ArrayList<>(2);
    list.add(getName());
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      list.add(Component.literal(material.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return list;
  }

  @Override
  public List<Component> getTooltipText() {
    // same as the JEI material icon, the name without its color
    List<Component> list = new ArrayList<>(2);
    list.add(Component.translatable(KEY_MATERIAL, getName()));
    if (Minecraft.getInstance().options.advancedItemTooltips) {
      list.add(Component.literal(material.getId().toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
    return list;
  }

  @Override
  public List<ClientTooltipComponent> getTooltip() {
    List<ClientTooltipComponent> tooltip = new ArrayList<>(TConstructEmiHelper.lines(getTooltipText()));
    EmiTooltipComponents.appendModName(tooltip, material.getId().getNamespace());
    tooltip.addAll(super.getTooltip());
    return tooltip;
  }

  /** Draws the colored material name, same as the JEI material title */
  public void renderTitle(GuiGraphics graphics) {
    graphics.drawString(Minecraft.getInstance().font, MaterialTooltipCache.getColoredDisplayName(material.getVariant()), 0, 1, -1, true);
  }

  @Override
  public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
    if ((flags & RENDER_ICON) != 0) {
      RenderSystem.enableDepthTest();
      graphics.renderFakeItem(ICONS.computeIfAbsent(material.getVariant(), id -> TinkerToolParts.repairKit.get().withMaterialForDisplay(id)), x, y);
      RenderSystem.disableBlend();
    }
  }

  /** Key of a material, its own type so it never matches another stack with the same ID (modifiers, patterns) */
  private record Key(MaterialId id) {}

  /** Saves material stacks in EMI favorites */
  public enum Serializer implements EmiStackSerializer<MaterialEmiStack> {
    INSTANCE;

    @Override
    public String getType() {
      return "tconstruct_material";
    }

    @Override
    public EmiStack create(ResourceLocation id, DataComponentPatch components, long amount) {
      MaterialId material = new MaterialId(id);
      if (MaterialRegistry.getMaterial(material) == IMaterial.UNKNOWN) {
        return EmiStack.EMPTY;
      }
      EmiStack stack = new MaterialEmiStack(MaterialVariant.of((MaterialVariantId) material));
      stack.setAmount(amount);
      return stack;
    }
  }
}
