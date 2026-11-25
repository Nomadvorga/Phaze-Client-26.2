package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.Locale;

/** The timer is submitted from the extracted fuse, never from a live TNT entity. */
@Mixin(TntRenderer.class)
abstract class TntCountdownMixin {
    @Inject(method = "submit", at = @At("TAIL"))
    private void phaze$countdown(TntRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                 CameraRenderState camera, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("tnt_countdown") || !PhazeRuntime.bool("tnt_countdown", "Show Text")) return;
        float fuse = Math.max(0, state.fuseRemainingInTicks);
        String text = switch (PhazeRuntime.text("tnt_countdown", "Time Format")) {
            case "Ticks" -> String.format(Locale.ROOT, "%.0f", fuse);
            case "0.0s" -> String.format(Locale.ROOT, "%.1fs", fuse / 20);
            default -> String.format(Locale.ROOT, "%.2fs", fuse / 20);
        };
        int color = PhazeRuntime.bool("tnt_countdown", "Dynamic Color")
                ? fuse > 40 ? 0xFF00FF88 : fuse > 20 ? 0xFFFFAA00 : 0xFFFF2222
                : PhazeRuntime.color("tnt_countdown", "Color", 0xFFFF3333);
        float scale = .025F * (float)Math.max(.5, Math.min(2.5, PhazeRuntime.number("tnt_countdown", "Scale")));
        pose.pushPose();
        pose.translate(0, 1.5, 0);
        pose.mulPose(camera.orientation);
        pose.scale(scale, -scale, scale);
        float x = -Minecraft.getInstance().font.width(text) / 2.0F;
        var sequence = Component.literal(text).getVisualOrderText();
        collector.submitText(pose, x, 0, sequence, false, Font.DisplayMode.SEE_THROUGH, 0xF000F0,
                color, PhazeRuntime.bool("tnt_countdown", "Text Background") ? 0x90000000 : 0, 0);
        collector.submitText(pose, x, 0, sequence, false, Font.DisplayMode.NORMAL, 0xF000F0, color, 0, 0);
        pose.popPose();
    }
}
