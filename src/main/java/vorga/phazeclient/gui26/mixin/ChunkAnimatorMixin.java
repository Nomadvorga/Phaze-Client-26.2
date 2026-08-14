package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;

@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class ChunkAnimatorMixin {
    /* Sodium replaces prepareChunkRenders wholesale.  Keeping this optional
       preserves the vanilla renderer path without making Sodium's merged
       LevelRenderer fail class transformation during startup. */
    @ModifyArgs(method = "prepareChunkRenders", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicUniforms$ChunkSectionInfo;<init>(Lorg/joml/Matrix4fc;IIIFII)V"))
    private void phaze$animateChunkUniform(Args args) {
        int x = args.get(1);
        int y = args.get(2);
        int z = args.get(3);
        Matrix4fc original = args.get(0);
        args.set(0, ChunkAnimatorRuntime.transform(original, x, y, z));
    }
}
