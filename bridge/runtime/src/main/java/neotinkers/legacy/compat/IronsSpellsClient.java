package neotinkers.legacy.compat;

import net.minecraft.client.model.HumanoidModel;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

/** Client side Iron's Spells 'n Spellbooks members that moved between its 1.20.1 and 1.21.1 versions, reached by reflection. */
public final class IronsSpellsClient {
    private static HumanoidModel.ArmPose staffArmPose;

    private IronsSpellsClient() {
    }

    /**
     * {@code StaffArmPose.STAFF_ARM_POS}: 1.20.1 made the pose with Forge's {@code ArmPose.create}, 1.21.1 declares it as a
     * NeoForge enum extension, {@code StaffArmPose.STAFF_ARM_POSE}.
     */
    public static HumanoidModel.ArmPose staffArmPose() {
        if (staffArmPose == null) {
            try {
                Object proxy = Class.forName("io.redspace.ironsspellbooks.render.StaffArmPose").getField("STAFF_ARM_POSE").get(null);
                staffArmPose = (HumanoidModel.ArmPose) ((EnumProxy<?>) proxy).getValue();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Iron's Spells has no StaffArmPose.STAFF_ARM_POSE", e);
            }
        }
        return staffArmPose;
    }
}
