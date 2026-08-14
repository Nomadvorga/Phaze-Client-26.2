package vorga.phazeclient.mixins;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.implement.features.modules.other.ChangeHand;

/**
 * Consolidated {@link ItemInHandRenderer} mixin: hand tweaks (offset
 * + scale on first-person items) and No-Hand-Sway (suppresses the
 * camera-following rotation). Different injection points / methods,
 * but same target class — merged for fewer mixin files.
 *
 * <h3>Hand tweaks</h3>
 * Inject at the {@code INVOKE} of {@code renderItem(...)} inside
 * {@code renderFirstPersonItem}, BEFORE shift. By that point vanilla
 * has already pushed its per-item transforms (equip offset, swing,
 * use-action) so {@code matrices.translate + scale} only mutates
 * the item mesh, not its anchor position. X is sign-corrected by
 * the active main arm so a left-handed flip mirrors the user-
 * configured offset symmetrically.
 *
 * <h3>No hand sway</h3>
 * MixinExtras' {@link WrapWithCondition} on the
 * {@code matrices.multiply(Quaternionfc)} calls inside the outer
 * {@code renderItem(F,MatrixStack,OrderedRenderCommandQueue,CPE,I)V} overload. Returning
 * {@code false} suppresses both quaternion multiplies (the pitch
 * and yaw lag rotations); returning {@code true} lets vanilla run
 * unchanged.
 *
 * <h3>Attribution</h3>
 * The no-sway part is adapted from {@code logwan.nohandsway.mixin.NoSwayMixin}
 * by O3kar (Apache License 2.0). See {@code THIRD_PARTY_LICENSES.md}
 * at the project root.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class HeldItemRendererMixin {

    // 1.21.11: renderFirstPersonItem's VertexConsumerProvider param became an
    // OrderedRenderCommandQueue, and the renderItem overload it calls lost the
    // `boolean leftHanded` arg while ModelTransformationMode was renamed to
    // ItemDisplayContext. Both the injection point descriptor and the handler
    // parameter list are updated to the real 1.21.11 shapes.
    @Inject(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"
            )
    )
    private void phaze$applyHandTweaks(
            AbstractClientPlayer player,
            float tickDelta,
            float pitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            PoseStack matrices,
            SubmitNodeCollector queue,
            int light,
            CallbackInfo ci
    ) {
        ChangeHand mod = ChangeHand.getInstance();
        if (mod == null || !mod.isEnabled()) {
            return;
        }

        // Mirror X when player's main arm has been flipped from
        // vanilla default (Right). Vanilla's per-item translates
        // already mirror via (arm == Right ? 1 : -1); without this
        // sign-match the user's X slider would point the wrong way
        // after a ChangeHand flip.
        float xSign = (player.getMainArm() == HumanoidArm.LEFT) ? -1.0f : 1.0f;

        boolean isMain = hand == InteractionHand.MAIN_HAND;
        if (isMain) {
            if (!mod.hasMainHandTransform()) return;
            matrices.translate(
                    mod.mainHandX.getValue() * xSign,
                    mod.mainHandY.getValue(),
                    mod.mainHandZ.getValue()
            );
            float scale = mod.mainHandScale.getValue();
            if (scale != 1.0f) {
                matrices.scale(scale, scale, scale);
            }
        } else {
            if (!mod.hasOffHandTransform()) return;
            matrices.translate(
                    mod.offHandX.getValue() * xSign,
                    mod.offHandY.getValue(),
                    mod.offHandZ.getValue()
            );
            float scale = mod.offHandScale.getValue();
            if (scale != 1.0f) {
                matrices.scale(scale, scale, scale);
            }
        }
    }

    // 1.21.11: the outer renderItem overload takes an OrderedRenderCommandQueue
    // instead of VertexConsumerProvider$Immediate, and MatrixStack.multiply is now
    // declared against the Quaternionfc interface rather than Quaternionf.
    // Still exactly two multiply(Quaternionfc) call sites in that method (the pitch
    // and yaw lag rotations), so the un-ordinal'd wrap keeps its original meaning.
    @WrapWithCondition(
            method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"
            )
    )
    private boolean phaze$skipHandSway(PoseStack instance, Quaternionfc rotation) {
        ChangeHand mod = ChangeHand.getInstance();
        if (mod == null || !mod.isEnabled() || !mod.noHandSway.isValue()) {
            return true;
        }
        return false;
    }
}
