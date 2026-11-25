package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Items;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.OldAnimations26;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandModulesMixin {
    @Unique private final PoseStack.Pose phaze$handBase = new PoseStack().last().copy();
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void phaze$customHandTransform(AbstractClientPlayer player, float frameInterp, float xRot,
                                           InteractionHand hand, float attack, ItemStack stack,
                                           float inverseArmHeight, PoseStack poseStack,
                                           SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (PhazeRuntime.enabled("changehand") && !stack.isEmpty() && !stack.has(DataComponents.MAP_ID)) {
            String prefix = hand == InteractionHand.MAIN_HAND ? "Main " : "Off ";
            float x = (float)PhazeRuntime.number("changehand", prefix + "X");
            float y = (float)PhazeRuntime.number("changehand", prefix + "Y");
            float z = (float)PhazeRuntime.number("changehand", prefix + "Z");
            float xSign = player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
            poseStack.translate(x * xSign, y, z);
        }
        phaze$handBase.set(poseStack.last());
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void phaze$itemLocalTransforms(AbstractClientPlayer player,float frameInterp,float xRot,
                                           InteractionHand hand,float attack,ItemStack stack,float equip,
                                           PoseStack pose,SubmitNodeCollector collector,int light,CallbackInfo ci) {
        boolean main=hand == InteractionHand.MAIN_HAND;
        int sign=player.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
        if (main && OldAnimations26.swordBlocking(player)) {
            pose.last().set(phaze$handBase);
            OldAnimations26.swordPose(pose,sign,equip,attack);
        }
        if (!main && stack.is(Items.SHIELD) && PhazeRuntime.enabled("no_render") && PhazeRuntime.bool("no_render", "Lower Shield")) {
            pose.translate(0,-.2F,0); pose.scale(.85F,.85F,.85F);
        }
        if (PhazeRuntime.enabled("oldanimations")) {
            if (main && stack.getItem() instanceof FishingRodItem && PhazeRuntime.bool("oldanimations", "1.7 Rod")) {
                pose.translate(sign*-.05F,.05F,-.05F); pose.mulPose(Axis.YP.rotationDegrees(sign*8)); pose.mulPose(Axis.XP.rotationDegrees(8));
            }
            if (stack.is(Items.BOW) && player.isUsingItem() && PhazeRuntime.bool("oldanimations", "1.7 Bow")) {
                pose.mulPose(Axis.YP.rotationDegrees(sign*25)); pose.translate(sign*.02F,0,0);
            }
        }
        if (PhazeRuntime.enabled("changehand")) {
            float scale=(float)PhazeRuntime.number("changehand",main?"Main Scale":"Off Scale");
            if (scale > 0 && scale != 1) pose.scale(scale,scale,scale);
        }
    }

    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isUsingItem()Z"))
    private boolean phaze$shieldBlocking(AbstractClientPlayer player,Operation<Boolean> original,
                                         @Local(argsOnly = true) InteractionHand hand,@Local(argsOnly = true) ItemStack stack) {
        return !(hand == InteractionHand.OFF_HAND && stack.is(Items.SHIELD) && OldAnimations26.swordBlocking(player))
                && original.call(player);
    }

    @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
    private void phaze$noReEquip(ItemStack from,ItemStack to,CallbackInfoReturnable<Boolean> cir) {
        if (PhazeRuntime.enabled("oldanimations") && PhazeRuntime.bool("oldanimations","No Re-Equip") && from.is(to.getItem())) cir.setReturnValue(true);
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float phaze$noAttackReEquip(LocalPlayer player,float partial) {
        return PhazeRuntime.enabled("oldanimations") && PhazeRuntime.bool("oldanimations","No Re-Equip") ? 1 : player.getItemSwapScale(partial);
    }

    @WrapWithCondition(method = "submitHandsWithItems", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"))
    private boolean phaze$removeHandSway(PoseStack poseStack, Quaternionfc rotation) {
        return !PhazeRuntime.enabled("changehand") || !PhazeRuntime.bool("changehand", "No Hand Sway");
    }
}
