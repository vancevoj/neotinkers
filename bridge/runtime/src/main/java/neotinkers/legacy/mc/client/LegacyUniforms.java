package neotinkers.legacy.mc.client;

import com.mojang.blaze3d.shaders.Uniform;

/** Dispatch for {@link LegacyUniformSetters}: super calls and defaults run the vanilla setter once. */
public final class LegacyUniforms {
    private static Uniform bypass;

    private LegacyUniforms() {
    }

    /** Whether the final setter should hand over to the legacy override */
    public static boolean dispatch(Uniform uniform) {
        if (bypass == uniform) {
            bypass = null;
            return false;
        }
        return uniform instanceof LegacyUniformSetters;
    }

    public static void set(Uniform uniform, float a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void set(Uniform uniform, float a0, float a1) {
        bypass = uniform;
        uniform.set(a0, a1);
    }

    public static void set(Uniform uniform, int a0, float a1) {
        bypass = uniform;
        uniform.set(a0, a1);
    }

    public static void set(Uniform uniform, float a0, float a1, float a2) {
        bypass = uniform;
        uniform.set(a0, a1, a2);
    }

    public static void set(Uniform uniform, org.joml.Vector3f a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void set(Uniform uniform, float a0, float a1, float a2, float a3) {
        bypass = uniform;
        uniform.set(a0, a1, a2, a3);
    }

    public static void set(Uniform uniform, org.joml.Vector4f a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void setSafe(Uniform uniform, float a0, float a1, float a2, float a3) {
        bypass = uniform;
        uniform.setSafe(a0, a1, a2, a3);
    }

    public static void setSafe(Uniform uniform, int a0, int a1, int a2, int a3) {
        bypass = uniform;
        uniform.setSafe(a0, a1, a2, a3);
    }

    public static void set(Uniform uniform, int a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void set(Uniform uniform, int a0, int a1) {
        bypass = uniform;
        uniform.set(a0, a1);
    }

    public static void set(Uniform uniform, int a0, int a1, int a2) {
        bypass = uniform;
        uniform.set(a0, a1, a2);
    }

    public static void set(Uniform uniform, int a0, int a1, int a2, int a3) {
        bypass = uniform;
        uniform.set(a0, a1, a2, a3);
    }

    public static void set(Uniform uniform, float[] a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void setMat2x2(Uniform uniform, float a0, float a1, float a2, float a3) {
        bypass = uniform;
        uniform.setMat2x2(a0, a1, a2, a3);
    }

    public static void setMat2x3(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5) {
        bypass = uniform;
        uniform.setMat2x3(a0, a1, a2, a3, a4, a5);
    }

    public static void setMat2x4(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7) {
        bypass = uniform;
        uniform.setMat2x4(a0, a1, a2, a3, a4, a5, a6, a7);
    }

    public static void setMat3x2(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5) {
        bypass = uniform;
        uniform.setMat3x2(a0, a1, a2, a3, a4, a5);
    }

    public static void setMat3x3(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8) {
        bypass = uniform;
        uniform.setMat3x3(a0, a1, a2, a3, a4, a5, a6, a7, a8);
    }

    public static void setMat3x4(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11) {
        bypass = uniform;
        uniform.setMat3x4(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
    }

    public static void setMat4x2(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7) {
        bypass = uniform;
        uniform.setMat4x2(a0, a1, a2, a3, a4, a5, a6, a7);
    }

    public static void setMat4x3(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11) {
        bypass = uniform;
        uniform.setMat4x3(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
    }

    public static void setMat4x4(Uniform uniform, float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11, float a12, float a13, float a14, float a15) {
        bypass = uniform;
        uniform.setMat4x4(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11, a12, a13, a14, a15);
    }

    public static void set(Uniform uniform, org.joml.Matrix4f a0) {
        bypass = uniform;
        uniform.set(a0);
    }

    public static void set(Uniform uniform, org.joml.Matrix3f a0) {
        bypass = uniform;
        uniform.set(a0);
    }
}
