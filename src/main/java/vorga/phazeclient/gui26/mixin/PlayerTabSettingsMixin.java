package vorga.phazeclient.gui26.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ports TabHud onto the 26.2 vanilla player-list renderer. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabSettingsMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "getPlayerInfos", at = @At("RETURN"), cancellable = true)
    private void phaze$selfFirst(CallbackInfoReturnable<List<PlayerInfo>> cir) {
        if (!PhazeRuntime.enabled("tab_hud") || !PhazeRuntime.bool("tab_hud", "Show Self On Top")
                || minecraft.player == null) return;
        List<PlayerInfo> source = cir.getReturnValue();
        if (source == null || source.size() < 2) return;
        UUID self = minecraft.player.getUUID();
        int selfIndex = -1;
        for (int i = 0; i < source.size(); i++) {
            if (source.get(i).getProfile().id().equals(self)) {
                selfIndex = i;
                break;
            }
        }
        if (selfIndex <= 0) return;
        List<PlayerInfo> reordered = new ArrayList<>(source);
        reordered.add(0, reordered.remove(selfIndex));
        cir.setReturnValue(List.copyOf(reordered));
    }

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void phaze$highlightSelf(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        if (!PhazeRuntime.enabled("tab_hud") || !PhazeRuntime.bool("tab_hud", "Highlight Own Name")
                || minecraft.player == null || info == null
                || !info.getProfile().id().equals(minecraft.player.getUUID()) || cir.getReturnValue() == null) return;
        cir.setReturnValue(cir.getReturnValue().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void phaze$numericPing(GuiGraphicsExtractor graphics, int slotWidth, int xo, int yo,
                                   PlayerInfo info, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("tab_hud") || !PhazeRuntime.bool("tab_hud", "Display Ping Number")) return;
        int ping = Math.max(0, info.getLatency());
        int color = 0xFFFFFFFF;
        if (PhazeRuntime.bool("tab_hud", "Dynamic Ping Color")) {
            color = ping < 70 ? 0xFF55FF55 : ping < 150 ? 0xFFFFFF55
                    : ping < 300 ? 0xFFFFAA00 : 0xFFFF5555;
        }
        String text = Integer.toString(ping);
        int x = xo + slotWidth - minecraft.font.width(text) - 2;
        graphics.text(minecraft.font, text, x, yo, color,
                PhazeRuntime.bool("tab_hud", "Ping Number Shadow"));
        ci.cancel();
    }
}
