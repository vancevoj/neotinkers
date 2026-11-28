package neotinkers.legacy.mc.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** {@code HumanoidModel.ArmPose.create(name, twoHanded, transformer)} from 1.20.1, on the runtime's spare poses. */
public final class LegacyArmPoses {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<String, HumanoidModel.ArmPose> BY_NAME = new HashMap<>();
    private static int nextOne;
    private static int nextTwo;

    private LegacyArmPoses() {
    }

    public static synchronized HumanoidModel.ArmPose create(String name, boolean twoHanded, IArmPoseTransformer transformer) {
        HumanoidModel.ArmPose existing = BY_NAME.get(name);
        if (existing != null) {
            return existing;
        }
        List<EnumProxy<HumanoidModel.ArmPose>> pool = twoHanded
                ? List.of(LegacyArmPoseProxies.TWO_0, LegacyArmPoseProxies.TWO_1, LegacyArmPoseProxies.TWO_2, LegacyArmPoseProxies.TWO_3,
                          LegacyArmPoseProxies.TWO_4, LegacyArmPoseProxies.TWO_5, LegacyArmPoseProxies.TWO_6, LegacyArmPoseProxies.TWO_7)
                : List.of(LegacyArmPoseProxies.ONE_0, LegacyArmPoseProxies.ONE_1, LegacyArmPoseProxies.ONE_2, LegacyArmPoseProxies.ONE_3,
                          LegacyArmPoseProxies.ONE_4, LegacyArmPoseProxies.ONE_5, LegacyArmPoseProxies.ONE_6, LegacyArmPoseProxies.ONE_7);
        Slot[] slots = twoHanded ? LegacyArmPoseProxies.TWO_HANDED : LegacyArmPoseProxies.ONE_HANDED;
        int index = twoHanded ? nextTwo++ : nextOne++;
        if (index >= pool.size()) {
            LOG.error("No spare arm pose left for legacy pose {} (all {} {} poses are in use); it falls back to ITEM",
                    name, pool.size(), twoHanded ? "two handed" : "one handed");
            return HumanoidModel.ArmPose.ITEM;
        }
        slots[index].delegate = transformer;
        HumanoidModel.ArmPose pose = pool.get(index).getValue();
        BY_NAME.put(name, pose);
        return pose;
    }

    /** Transformer of a spare pose; empty until a legacy addon claims the pose. */
    public static final class Slot implements IArmPoseTransformer {
        volatile IArmPoseTransformer delegate;

        @Override
        public void applyTransform(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
            IArmPoseTransformer d = delegate;
            if (d != null) {
                d.applyTransform(model, entity, arm);
            }
        }
    }
}
