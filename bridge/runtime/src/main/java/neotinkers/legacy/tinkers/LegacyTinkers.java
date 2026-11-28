package neotinkers.legacy.tinkers;

import neotinkers.legacy.mc.LegacyAttributes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.common.TinkerEffect;
import slimeknights.tconstruct.library.tools.capability.ToolCapabilityProvider;
import slimeknights.tconstruct.library.tools.helper.TooltipBuilder;
import slimeknights.tconstruct.library.tools.stat.INumericToolStat;

import java.util.UUID;

/** The few places where the Neo Tinkers API differs from Tinkers' Construct 3 for 1.20.1. */
public final class LegacyTinkers {
    private LegacyTinkers() {
    }

    /** The legacy modifier id was a UUID string. */
    public static TinkerEffect addAttributeModifier(TinkerEffect effect, Attribute attribute, String uuid, double amount,
                                                    AttributeModifier.Operation operation) {
        return effect.addAttributeModifier(LegacyAttributes.holder(attribute), LegacyAttributes.id(UUID.fromString(uuid)), amount, operation);
    }

    public static TooltipBuilder addWithAttribute(TooltipBuilder builder, INumericToolStat<?> stat, Attribute attribute) {
        return builder.addWithAttribute(stat, LegacyAttributes.holder(attribute));
    }

    /**
     * Per stack tool capability providers are gone: Neo Tinkers registers the tool capabilities for every modifiable
     * item itself, so legacy code creating one (in Forge's never called {@code initCapabilities}) gets nothing.
     */
    public static ToolCapabilityProvider toolCapabilityProvider(ItemStack stack) {
        return null;
    }
}
