package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class ChunkBlockEntityMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void phaze$hideContainerDuringChunkAnimation(BlockEntityRenderState state, PoseStack pose,
                                                          SubmitNodeCollector collector,
                                                          CameraRenderState camera, CallbackInfo ci) {
        if (state.blockEntityType != BlockEntityTypes.CHEST
                && state.blockEntityType != BlockEntityTypes.TRAPPED_CHEST
                && state.blockEntityType != BlockEntityTypes.ENDER_CHEST
                && state.blockEntityType != BlockEntityTypes.SHULKER_BOX
                && state.blockEntityType != BlockEntityTypes.BARREL) return;
        if (ChunkAnimatorRuntime.animating(state.blockPos)) ci.cancel();
    }
}
