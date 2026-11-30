package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.shaders.Uniform;

/**
 * Uniform setters 1.21.1 made final, for 1.20.1 uniform subclasses that overrode them (Sakura Tinker's shader
 * uniforms upload through their own code): the runtime's Uniform mixin calls these instead of the final setter. A
 * subclass that did not override one gets the vanilla setter.
 */
public interface LegacyUniformSetters {
    default void neotinkers$set(float a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$set(float a0, float a1) {
        LegacyUniforms.set((Uniform) this, a0, a1);
    }

    default void neotinkers$set(int a0, float a1) {
        LegacyUniforms.set((Uniform) this, a0, a1);
    }

    default void neotinkers$set(float a0, float a1, float a2) {
        LegacyUniforms.set((Uniform) this, a0, a1, a2);
    }

    default void neotinkers$set(org.joml.Vector3f a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$set(float a0, float a1, float a2, float a3) {
        LegacyUniforms.set((Uniform) this, a0, a1, a2, a3);
    }

    default void neotinkers$set(org.joml.Vector4f a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$setSafe(float a0, float a1, float a2, float a3) {
        LegacyUniforms.setSafe((Uniform) this, a0, a1, a2, a3);
    }

    default void neotinkers$setSafe(int a0, int a1, int a2, int a3) {
        LegacyUniforms.setSafe((Uniform) this, a0, a1, a2, a3);
    }

    default void neotinkers$set(int a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$set(int a0, int a1) {
        LegacyUniforms.set((Uniform) this, a0, a1);
    }

    default void neotinkers$set(int a0, int a1, int a2) {
        LegacyUniforms.set((Uniform) this, a0, a1, a2);
    }

    default void neotinkers$set(int a0, int a1, int a2, int a3) {
        LegacyUniforms.set((Uniform) this, a0, a1, a2, a3);
    }

    default void neotinkers$set(float[] a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$setMat2x2(float a0, float a1, float a2, float a3) {
        LegacyUniforms.setMat2x2((Uniform) this, a0, a1, a2, a3);
    }

    default void neotinkers$setMat2x3(float a0, float a1, float a2, float a3, float a4, float a5) {
        LegacyUniforms.setMat2x3((Uniform) this, a0, a1, a2, a3, a4, a5);
    }

    default void neotinkers$setMat2x4(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7) {
        LegacyUniforms.setMat2x4((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7);
    }

    default void neotinkers$setMat3x2(float a0, float a1, float a2, float a3, float a4, float a5) {
        LegacyUniforms.setMat3x2((Uniform) this, a0, a1, a2, a3, a4, a5);
    }

    default void neotinkers$setMat3x3(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8) {
        LegacyUniforms.setMat3x3((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7, a8);
    }

    default void neotinkers$setMat3x4(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11) {
        LegacyUniforms.setMat3x4((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
    }

    default void neotinkers$setMat4x2(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7) {
        LegacyUniforms.setMat4x2((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7);
    }

    default void neotinkers$setMat4x3(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11) {
        LegacyUniforms.setMat4x3((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
    }

    default void neotinkers$setMat4x4(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11, float a12, float a13, float a14, float a15) {
        LegacyUniforms.setMat4x4((Uniform) this, a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11, a12, a13, a14, a15);
    }

    default void neotinkers$set(org.joml.Matrix4f a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }

    default void neotinkers$set(org.joml.Matrix3f a0) {
        LegacyUniforms.set((Uniform) this, a0);
    }
}
