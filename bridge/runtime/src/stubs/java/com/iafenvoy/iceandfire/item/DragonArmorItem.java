package com.iafenvoy.iceandfire.item;

import com.iafenvoy.iceandfire.data.DragonArmorMaterial;
import com.iafenvoy.iceandfire.data.DragonArmorPart;
import net.minecraft.world.item.Item;

/** Compile only stub of Ice and Fire: Community Edition 2.x for 1.21.1: the dragon armor item. Never packaged. */
public class DragonArmorItem extends Item {
    public final DragonArmorMaterial type;
    public final DragonArmorPart dragonSlot;

    public DragonArmorItem(DragonArmorMaterial type, DragonArmorPart dragonSlot) {
        super(new Properties());
        this.type = type;
        this.dragonSlot = dragonSlot;
    }
}
