package vorga.phazeclient.mixins;

import com.mojang.blaze3d.opengl.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.api.system.colorcorrection.WorldColorShaderHelper;

/**
 * Used to push the {@code PhazeBlockColor} / {@code PhazeFluidColor} /
 * {@code PhazePlayerColor} / {@code PhazeEntityColor} uniforms into
 * whatever core shader had just been made current.
 *
 * <h3>1.21.11 port note - this mixin is inert</h3>
 * TODO(1.21.11): {@code ShaderProgram.bind()} no longer exists. In
 * 1.21.11 {@code ShaderProgram} is a passive handle - {@code create},
 * {@code set(List, List)}, {@code getUniform}, {@code getGlRef},
 * {@code close} - and it never makes itself current. Program binding
 * moved into the GL backend ({@code com.mojang.blaze3d.opengl}), driven
 * per render pass by the command encoder, and {@code GlUniform} is now
 * an empty marker interface because per-draw uniforms travel in std140
 * UBOs instead of {@code glUniform*} calls.
 *
 * <p>Consequence: {@link WorldColorShaderHelper}'s raw-GL upload path
 * (it reads {@code GL_CURRENT_PROGRAM} and calls
 * {@code glGetUniformLocation}/{@code glUniform4f}) has no point at which
 * it can legally run, so the shader-uniform half of world colour
 * correction for BLOCKS / FLUIDS / PLAYERS / ENTITIES is dead. The
 * vertex-level path ({@code TintingVertexConsumerProvider}) is
 * unaffected.
 *
 * <p>Kept with an explicit {@code require = 0} rather than deleted so the
 * intent survives: reviving this needs a hook in the GL backend's render
 * pass setup, or the Phaze values need to be moved into a real UBO the
 * patched shaders can read.
 */
@Mixin(GlProgram.class)
public abstract class ShaderProgramWorldColorMixin {
    @Unique
    private boolean phaze$worldColorProgramRegistered;

    // TODO(1.21.11): target method "bind" is gone from ShaderProgram - see class javadoc.
    // require = 0 keeps this a no-op instead of a load-time failure.
    @Inject(method = "bind", at = @At("TAIL"), require = 0)
    private void phaze$uploadTerrainUniformsOnBind(CallbackInfo ci) {
        if (!phaze$worldColorProgramRegistered) {
            WorldColorShaderHelper.registerCurrentProgramInstance();
            phaze$worldColorProgramRegistered = true;
        }
        WorldColorShaderHelper.uploadTerrainUniformsToCurrentGlProgram();
    }
}
