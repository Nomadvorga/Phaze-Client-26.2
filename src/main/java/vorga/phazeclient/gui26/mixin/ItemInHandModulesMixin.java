package vorga.phazeclient.gui26.mixin;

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
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandModulesMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void phaze$customHandTransform(AbstractClientPlayer player, float frameInterp, float xRot,
                                           InteractionHand hand, float attack, ItemStack stack,
                                           float inverseArmHeight, PoseStack poseStack,
                                           SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("changehand")) return;
        String prefix = hand == InteractionHand.MAIN_HAND ? "Main " : "Off ";
        float x = (float)PhazeRuntime.number("changehand", prefix + "X");
        float y = (float)PhazeRuntime.number("changehand", prefix + "Y");
        float z = (float)PhazeRuntime.number("changehand", prefix + "Z");
        float scale = (float)PhazeRuntime.number("changehand", prefix + "Scale");
        if (scale <= 0.0F) scale = 1.0F;
        float xSign = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
        poseStack.translate(x * xSign, y, z);
        poseStack.scale(scale, scale, scale);
    }

    @WrapWithCondition(method = "submitHandsWithItems", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"))
    private boolean phaze$removeHandSway(PoseStack poseStack, Quaternionfc rotation) {
        return !PhazeRuntime.enabled("changehand") || !PhazeRuntime.bool("changehand", "No Hand Sway");
    }
}
