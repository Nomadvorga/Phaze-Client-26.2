package vorga.phazeclient.mixins;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.implement.features.modules.other.NoRender;

/**
 * Cancels the burning-fire overlay quad drawn over the player's view
 * while {@link net.minecraft.world.entity.Entity#isOnFire()} is true.
 *
 * <p>In 1.21.11 the entry point is the private-static
 * {@code InGameOverlayRenderer.renderFireOverlay(MatrixStack, VertexConsumerProvider, Sprite)}
 * (verified by class disassembly: the public {@code renderOverlays}
 * funnel dispatches into three private overlay-draw methods - fire,
 * underwater, in-wall - each of which is the actual quad-submission
 * site; {@code renderOverlays} invokes this one at bytecode offset
 * 159). Cancelling at HEAD skips both the texture bind and the
 * vertex submission, so no fire geometry is uploaded for those
 * frames.
 *
 * <p>1.21.11 moved the sprite lookup out of the draw method and now
 * passes the resolved {@link TextureAtlasSprite} in as a third parameter (the
 * atlas is owned by the renderer's {@code SpriteHolder}), so the
 * descriptor grew one argument compared to 1.21.4. The handler takes
 * it and ignores it - we cancel before anything is drawn, so the
 * sprite is irrelevant to us; it only has to be present so the
 * injector's parameter list matches the target's.
 *
 * <p>Mojang dropped the {@code MinecraftClient} parameter and added
 * a {@code VertexConsumerProvider} when they migrated overlays to
 * the new buffer-builder pipeline; the previous mixin (which
 * targeted the 1.20-style {@code (MinecraftClient, MatrixStack)}
 * sig) silently failed to attach in 1.21.4 because no method with
 * that descriptor exists anymore.
 *
 * <p>The mob's fire feature on third-person entity models is
 * intentionally NOT touched: the user wants the screen overlay
 * gone (which obscures their view), not the cosmetic fire on
 * burning entities (which is information they want to see).
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class InGameOverlayRendererNoFireMixin {

    @Inject(method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private static void phaze$skipFireOverlay(PoseStack matrices, MultiBufferSource vertexConsumers, TextureAtlasSprite sprite, CallbackInfo ci) {
        NoRender mod = NoRender.getInstance();
        if (mod != null && mod.isEnabled() && mod.fire.isValue()) {
            ci.cancel();
        }
    }
}
