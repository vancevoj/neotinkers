// Compile only stub of the L2 Damage Tracker 3 (1.21.1, xkmc, LGPL) damage modifier; never packaged.
package dev.xkmc.l2damagetracker.contents.attack;

public interface DamageModifier {
    static DamageModifier nonlinearMiddle(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier nonlinearPre(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier nonlinearFinal(int order, it.unimi.dsi.fastutil.floats.Float2FloatFunction func, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier multAttr(float value, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier add(float value, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier multBase(float value, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier multTotal(float value, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }

    static DamageModifier addExtra(float value, net.minecraft.resources.ResourceLocation id) {
        throw new AbstractMethodError();
    }
}
