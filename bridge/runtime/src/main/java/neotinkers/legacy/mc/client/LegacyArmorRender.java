package neotinkers.legacy.mc.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import net.neoforged.neoforge.client.ClientHooks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Armor and head rendering calls of 1.20.1 renderers whose 1.21.1 twins take other arguments. */
public final class LegacyArmorRender {
    private LegacyArmorRender() {
    }

    /** {@code ItemRenderer.getArmorFoilBuffer(buffer, type, noEntity, foil)}: 1.21.1 has no first flag */
    public static VertexConsumer getArmorFoilBuffer(MultiBufferSource buffer, RenderType type, boolean noEntity, boolean foil) {
        return ItemRenderer.getArmorFoilBuffer(buffer, type, foil);
    }

    /**
     * {@code ForgeHooksClient.getArmorTexture(entity, stack, path, slot, type)}: the texture path of the armor layer, asked from
     * the item like 1.21.1 does ({@code type} "" is the base layer, "_overlay" the dyed overlay).
     */
    public static String getArmorTexture(Entity entity, ItemStack stack, String path, EquipmentSlot slot, String type) {
        if (stack.getItem() instanceof ArmorItem armor) {
            List<ArmorMaterial.Layer> layers = armor.getMaterial().value().layers();
            if (!layers.isEmpty()) {
                ArmorMaterial.Layer layer = "_overlay".equals(type) && layers.size() > 1 ? layers.get(1) : layers.get(0);
                return ClientHooks.getArmorTexture(entity, stack, layer, slot == EquipmentSlot.LEGS, slot).toString();
            }
        }
        return path;
    }

    /** {@code NbtUtils.readGameProfile(tag)} of the 1.20.1 skull owner format (Name, Id); 1.21.1 reads profiles with a codec */
    @Nullable
    public static GameProfile readGameProfile(CompoundTag tag) {
        String name = tag.getString("Name");
        UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : net.minecraft.Util.NIL_UUID;
        if (name.isEmpty() && id.equals(net.minecraft.Util.NIL_UUID)) {
            return null;
        }
        return new GameProfile(id, name);
    }

    /** {@code SkullBlockRenderer.getRenderType(type, profile)}: 1.21.1 takes a resolvable profile */
    public static RenderType getRenderType(SkullBlock.Type type, @Nullable GameProfile profile) {
        return SkullBlockRenderer.getRenderType(type, profile == null ? null : new ResolvableProfile(profile));
    }

    /** {@code DyeColor.getTextureDiffuseColors()}: the color as red, green and blue fractions (1.21.1 packs it into an int) */
    public static float[] getTextureDiffuseColors(net.minecraft.world.item.DyeColor color) {
        int c = color.getTextureDiffuseColor();
        return new float[] {(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f};
    }
}
