package neotinkers.legacy.mc.client;

import net.minecraft.client.model.HumanoidModel;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

/**
 * Spare arm poses added to {@link HumanoidModel.ArmPose} through the runtime's enum extensions (1.20.1 code made them
 * with {@code ArmPose.create} at run time, which NeoForge 21.1 removed). Each spare forwards to a transformer slot that
 * {@link LegacyArmPoses#create} fills. Only proxies live here: resolving them in this class would run while the enum
 * is still being initialized.
 */
public final class LegacyArmPoseProxies {
    static final int PER_KIND = 8;
    static final LegacyArmPoses.Slot[] ONE_HANDED = slots();
    static final LegacyArmPoses.Slot[] TWO_HANDED = slots();

    public static final EnumProxy<HumanoidModel.ArmPose> ONE_0 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[0]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_1 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[1]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_2 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[2]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_3 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[3]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_4 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[4]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_5 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[5]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_6 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[6]);
    public static final EnumProxy<HumanoidModel.ArmPose> ONE_7 = new EnumProxy<>(HumanoidModel.ArmPose.class, false, ONE_HANDED[7]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_0 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[0]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_1 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[1]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_2 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[2]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_3 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[3]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_4 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[4]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_5 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[5]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_6 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[6]);
    public static final EnumProxy<HumanoidModel.ArmPose> TWO_7 = new EnumProxy<>(HumanoidModel.ArmPose.class, true, TWO_HANDED[7]);

    private LegacyArmPoseProxies() {
    }

    private static LegacyArmPoses.Slot[] slots() {
        LegacyArmPoses.Slot[] s = new LegacyArmPoses.Slot[PER_KIND];
        for (int i = 0; i < PER_KIND; i++) {
            s[i] = new LegacyArmPoses.Slot();
        }
        return s;
    }
}
