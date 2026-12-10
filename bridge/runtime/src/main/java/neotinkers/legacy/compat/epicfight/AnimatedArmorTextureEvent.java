package neotinkers.legacy.compat.epicfight;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;

/** Epic Fight 20.x's {@code AnimatedArmorTextureEvent} (game bus, client), posted from 21.17's render hook. */
public class AnimatedArmorTextureEvent extends Event {
    private final yesman.epicfight.api.client.event.types.render.AnimatedArmorTextureEvent event;

    public AnimatedArmorTextureEvent(yesman.epicfight.api.client.event.types.render.AnimatedArmorTextureEvent event) {
        this.event = event;
    }

    public ResourceLocation getResultLocation() {
        return event.getResultLocation();
    }

    public void setResultLocation(ResourceLocation location) {
        event.setResultLocation(location);
    }

    public LivingEntity getLivingEntity() {
        return event.getLivingEntity();
    }

    public ItemStack getItemstack() {
        return event.getItemStack();
    }

    public EquipmentSlot getEquipmentSlot() {
        return event.getEquipmentSlot();
    }

    public HumanoidModel<?> getOriginalModel() {
        return event.getOriginalModel();
    }
}
