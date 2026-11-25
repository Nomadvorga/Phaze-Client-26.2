package vorga.phazeclient.gui26;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemUseAnimation;

public final class OldAnimations26 {
    private OldAnimations26() { }
    public static boolean swordBlocking(Player player) {
        if (!PhazeRuntime.enabled("oldanimations") || !PhazeRuntime.bool("oldanimations", "Sword Blocking")
                || !player.getMainHandItem().is(ItemTags.SWORDS)) return false;
        if (player.isUsingItem()) {
            var active=player.getUseItem();
            if (active.is(Items.SHIELD) || active.is(ItemTags.SWORDS)) return true;
            if (active.getUseAnimation() == ItemUseAnimation.EAT || active.getUseAnimation() == ItemUseAnimation.DRINK) return false;
        }
        Minecraft mc=Minecraft.getInstance();
        return player == mc.player && mc.gui.screen() == null && mc.options.keyUse.isDown();
    }
    public static void swordPose(PoseStack pose,int sign,float equip,float swing) {
        pose.translate(sign*.56F,-.52F-equip*.6F,-.72F);
        float g=Mth.sin(Mth.sqrt(swing)*(float)Math.PI);
        if (swing > 0) pose.translate(sign*-g*.2F,Mth.sin(Mth.sqrt(swing)*(float)(Math.PI*2))*.1F,-g*.1F);
        pose.translate(sign*-.14142136F,.08F,.14142136F);
        pose.mulPose(Axis.XP.rotationDegrees(-102.25F));
        pose.mulPose(Axis.YP.rotationDegrees(sign*13.365F));
        pose.mulPose(Axis.ZP.rotationDegrees(sign*78.05F));
        if (swing > 0) { pose.mulPose(Axis.XP.rotationDegrees(g*-25)); pose.mulPose(Axis.YP.rotationDegrees(sign*g*15)); }
    }
}
