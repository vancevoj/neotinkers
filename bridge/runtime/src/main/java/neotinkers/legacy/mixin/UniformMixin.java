package neotinkers.legacy.mixin;

import com.mojang.blaze3d.shaders.Uniform;
import neotinkers.legacy.mc.client.LegacyUniformSetters;
import neotinkers.legacy.mc.client.LegacyUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Final Uniform setters hand over to a 1.20.1 subclass's overrides ({@link LegacyUniformSetters}). */
@Mixin(value = Uniform.class, remap = false)
public abstract class UniformMixin {
    @Inject(method = "set(F)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set0(float a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "set(FF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set1(float a0, float a1, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1);
            ci.cancel();
        }
    }

    @Inject(method = "set(IF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set2(int a0, float a1, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1);
            ci.cancel();
        }
    }

    @Inject(method = "set(FFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set3(float a0, float a1, float a2, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1, a2);
            ci.cancel();
        }
    }

    @Inject(method = "set(Lorg/joml/Vector3f;)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set4(org.joml.Vector3f a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "set(FFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set5(float a0, float a1, float a2, float a3, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1, a2, a3);
            ci.cancel();
        }
    }

    @Inject(method = "set(Lorg/joml/Vector4f;)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set6(org.joml.Vector4f a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "setSafe(FFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setSafe7(float a0, float a1, float a2, float a3, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setSafe(a0, a1, a2, a3);
            ci.cancel();
        }
    }

    @Inject(method = "setSafe(IIII)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setSafe8(int a0, int a1, int a2, int a3, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setSafe(a0, a1, a2, a3);
            ci.cancel();
        }
    }

    @Inject(method = "set(I)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set9(int a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "set(II)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set10(int a0, int a1, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1);
            ci.cancel();
        }
    }

    @Inject(method = "set(III)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set11(int a0, int a1, int a2, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1, a2);
            ci.cancel();
        }
    }

    @Inject(method = "set(IIII)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set12(int a0, int a1, int a2, int a3, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0, a1, a2, a3);
            ci.cancel();
        }
    }

    @Inject(method = "set([F)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set13(float[] a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "setMat2x2(FFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat2x214(float a0, float a1, float a2, float a3, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat2x2(a0, a1, a2, a3);
            ci.cancel();
        }
    }

    @Inject(method = "setMat2x3(FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat2x315(float a0, float a1, float a2, float a3, float a4, float a5, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat2x3(a0, a1, a2, a3, a4, a5);
            ci.cancel();
        }
    }

    @Inject(method = "setMat2x4(FFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat2x416(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat2x4(a0, a1, a2, a3, a4, a5, a6, a7);
            ci.cancel();
        }
    }

    @Inject(method = "setMat3x2(FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat3x217(float a0, float a1, float a2, float a3, float a4, float a5, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat3x2(a0, a1, a2, a3, a4, a5);
            ci.cancel();
        }
    }

    @Inject(method = "setMat3x3(FFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat3x318(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat3x3(a0, a1, a2, a3, a4, a5, a6, a7, a8);
            ci.cancel();
        }
    }

    @Inject(method = "setMat3x4(FFFFFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat3x419(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat3x4(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
            ci.cancel();
        }
    }

    @Inject(method = "setMat4x2(FFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat4x220(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat4x2(a0, a1, a2, a3, a4, a5, a6, a7);
            ci.cancel();
        }
    }

    @Inject(method = "setMat4x3(FFFFFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat4x321(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat4x3(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11);
            ci.cancel();
        }
    }

    @Inject(method = "setMat4x4(FFFFFFFFFFFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$setMat4x422(float a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, float a10, float a11, float a12, float a13, float a14, float a15, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$setMat4x4(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11, a12, a13, a14, a15);
            ci.cancel();
        }
    }

    @Inject(method = "set(Lorg/joml/Matrix4f;)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set23(org.joml.Matrix4f a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }

    @Inject(method = "set(Lorg/joml/Matrix3f;)V", at = @At("HEAD"), cancellable = true)
    private void neotinkersLegacy$set24(org.joml.Matrix3f a0, CallbackInfo ci) {
        if (LegacyUniforms.dispatch((Uniform) (Object) this)) {
            ((LegacyUniformSetters) this).neotinkers$set(a0);
            ci.cancel();
        }
    }
}
