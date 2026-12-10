package neotinkers.legacy.compat.l2;

import dev.xkmc.modulargolems.content.entity.dog.DogGolemModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;

/** Client side Modular Golems 2 (1.20.1) members that Modular Golems 3 dropped (Extended Tinker's golem armor renderers). */
public final class ModularGolemsClient {
    /** The parts of a dog golem model, and the part each holds inside (the wolf model's head and tail) */
    private static final String[] DOG_PARTS = {"head", "body", "upper_body", "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg", "tail"};
    private static final String[] DOG_INNER = {"real_head", "real_tail"};

    private ModularGolemsClient() {
    }

    /** {@code GolemEquipmentModels.DOG_ARMOR}: Modular Golems 3 draws dog armor on the wolf armor model */
    public static ModelLayerLocation dogArmorLayer() {
        return ModelLayers.WOLF_ARMOR;
    }

    /** {@code model.copyFrom(other)}: the pose of each part of the other dog model */
    public static void copyFrom(DogGolemModel model, DogGolemModel other) {
        copyParts(model.root(), other.root());
    }

    private static void copyParts(ModelPart to, ModelPart from) {
        for (String name : DOG_PARTS) {
            if (to.hasChild(name) && from.hasChild(name)) {
                ModelPart a = to.getChild(name);
                ModelPart b = from.getChild(name);
                a.copyFrom(b);
                a.visible = b.visible;
                for (String inner : DOG_INNER) {
                    if (a.hasChild(inner) && b.hasChild(inner)) {
                        a.getChild(inner).copyFrom(b.getChild(inner));
                    }
                }
            }
        }
    }
}
