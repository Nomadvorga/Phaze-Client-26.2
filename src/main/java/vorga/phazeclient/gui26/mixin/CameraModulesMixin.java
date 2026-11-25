package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.AnimationEasing;
import vorga.phazeclient.gui26.FreeLookRuntime;

@Mixin(Camera.class)
abstract class CameraModulesMixin {
    @Shadow public abstract void setRotation(float yRot, float xRot);
    @Unique private float phaze$smoothYaw = Float.NaN;
    @Unique private float phaze$smoothPitch = Float.NaN;
    @Unique private long phaze$lastSmoothFrame;
    @Unique private CameraType phaze$lastCameraType;
    @Unique private CameraType phaze$f5CameraType;
    @Unique private float phaze$f5Distance = 4.0F;
    @Unique private long phaze$f5Started;

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void phaze$zoomFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        if (PhazeRuntime.enabled("zoom")) cir.setReturnValue(ClientModuleHooks.applyZoom(cir.getReturnValue()));
    }

    @ModifyArgs(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;setupPerspective(FFFFF)V"))
    private void phaze$aspectRatio(Args args) {
        if (!PhazeRuntime.enabled("aspect_ratio")) return;
        float height = args.get(4);
        args.set(3, height * aspect());
    }

    /**
     * 26.2 builds the terrain culling frustum before setupPerspective is
     * called.  Updating only setupPerspective therefore renders a wider
     * image while chunks are still rejected against the vanilla aspect.
     * Keep the culling projection on the exact same aspect as the camera.
     */
    @ModifyArgs(method = "createProjectionMatrixForCulling", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;perspective(FFFFZ)Lorg/joml/Matrix4f;"))
    private void phaze$aspectRatioCullFrustum(Args args) {
        if (PhazeRuntime.enabled("aspect_ratio")) args.set(1, aspect());
    }

    private static float aspect() {
        if (!PhazeRuntime.bool("aspect_ratio", "Use Preset")) {
            return (float)Math.max(.5, Math.min(4.0, PhazeRuntime.number("aspect_ratio", "Aspect Factor")));
        }
        String preset = PhazeRuntime.text("aspect_ratio", "Aspect Preset");
        int split = preset.indexOf(':');
        if (split > 0 && split < preset.length() - 1) {
            try {
                float width = Float.parseFloat(preset.substring(0, split));
                float height = Float.parseFloat(preset.substring(split + 1));
                if (width > 0.0F && height > 0.0F) return Mth.clamp(width / height, .5F, 4.0F);
            } catch (NumberFormatException ignored) { }
        }
        return 16.0F / 9.0F;
    }

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private void phaze$smoothCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
        Camera camera = (Camera)(Object)this;
        // setupPerspective takes near/far/FOV/width/height in 26.2, not yaw/pitch.
        // Set orientation before culling as well as before render-state extraction.
        if (FreeLookRuntime.active()) setRotation(FreeLookRuntime.yaw(), FreeLookRuntime.pitch());
        if (!PhazeRuntime.enabled("smooth_camera")) {
            phaze$smoothYaw = phaze$smoothPitch = Float.NaN;
            phaze$lastSmoothFrame = 0L;
            phaze$lastCameraType = null;
            return;
        }
        CameraType cameraType = net.minecraft.client.Minecraft.getInstance().options.getCameraType();
        float targetYaw = camera.yRot();
        float targetPitch = camera.xRot();
        long now = System.nanoTime();
        if (Float.isNaN(phaze$smoothYaw) || phaze$lastCameraType != cameraType) {
            phaze$smoothYaw = targetYaw;
            phaze$smoothPitch = targetPitch;
            phaze$lastCameraType = cameraType;
            phaze$lastSmoothFrame = now;
            return;
        }
        float dt = phaze$lastSmoothFrame == 0L ? 1.0F / 60.0F
                : Mth.clamp((now - phaze$lastSmoothFrame) / 1_000_000_000.0F, 0.0F, .1F);
        phaze$lastSmoothFrame = now;
        float smoothness = Mth.clamp((float)PhazeRuntime.number("smooth_camera", "Smoothness"), .05F, .95F);
        float halfLife = smoothness * .15F;
        float factor = 1.0F - (float)Math.pow(.5, dt / Math.max(.0001F, halfLife));
        phaze$smoothYaw += Mth.wrapDegrees(targetYaw - phaze$smoothYaw) * factor;
        phaze$smoothPitch += (targetPitch - phaze$smoothPitch) * factor;
        setRotation(phaze$smoothYaw, phaze$smoothPitch);
    }

    @Unique
    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void phaze$beginPerspectiveAnimation(float partialTicks, CallbackInfo ci) {
        CameraType current = net.minecraft.client.Minecraft.getInstance().options.getCameraType();
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Smooth F5")) {
            phaze$f5CameraType = current;
            phaze$f5Distance = current.isFirstPerson() ? 0.0F : 4.0F;
            phaze$f5Started = 0L;
            return;
        }
        long now = System.nanoTime();
        if (phaze$f5CameraType == null) {
            phaze$f5CameraType = current;
            phaze$f5Distance = current.isFirstPerson() ? 0.0F : 4.0F;
        } else if (phaze$f5CameraType != current) {
            if (!current.isFirstPerson()) {
                // BACK -> FRONT must start at the player as well. Interpolating
                // the vanilla clip distance (rather than an old world-space
                // position) prevents the camera flying in from behind.
                phaze$f5Distance = 0.0F;
                phaze$f5Started = now;
            } else {
                phaze$f5Distance = 0.0F;
                phaze$f5Started = 0L;
            }
            phaze$f5CameraType = current;
        }
        if (!current.isFirstPerson() && phaze$f5Started != 0L) {
            double speed = Math.max(1.0, PhazeRuntime.number("animations", "F5 Animation Speed"));
            double duration = 3.5 / speed;
            float linear = Mth.clamp((float)((now - phaze$f5Started) / 1_000_000_000.0 / duration), 0.0F, 1.0F);
            float eased = phaze$easing(linear, PhazeRuntime.text("animations", "F5 Interpolation"));
            phaze$f5Distance = 4.0F * eased;
            if (linear >= 1.0F) {
                phaze$f5Started = 0L;
                phaze$f5Distance = 4.0F;
            }
        }
    }

    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float phaze$perspectiveDistance(float vanillaDistance) {
        if (!PhazeRuntime.enabled("animations") || !PhazeRuntime.bool("animations", "Smooth F5")) {
            return vanillaDistance;
        }
        CameraType current = net.minecraft.client.Minecraft.getInstance().options.getCameraType();
        return current.isFirstPerson() ? vanillaDistance
                : vanillaDistance * Mth.clamp(phaze$f5Distance / 4.0F, 0.0F, 1.0F);
    }

    @Unique
    private static float phaze$easing(float value, String name) {
        return AnimationEasing.apply(value, name);
    }

    @Unique
    private static float phaze$bounce(float p) {
        float n = 7.5625F;
        float d = 2.75F;
        if (p < 1.0F / d) return n * p * p;
        if (p < 2.0F / d) { p -= 1.5F / d; return n * p * p + .75F; }
        if (p < 2.5F / d) { p -= 2.25F / d; return n * p * p + .9375F; }
        p -= 2.625F / d;
        return n * p * p + .984375F;
    }
}
