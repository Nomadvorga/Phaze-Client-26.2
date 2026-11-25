package vorga.phazeclient.gui26.mixin;

import net.minecraft.ChatFormatting;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.hud.HudOverlay;
import vorga.phazeclient.gui26.hud.TabSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ports TabHud onto the 26.2 vanilla player-list renderer. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabSettingsMixin {
    @Shadow @Final private Minecraft minecraft;
    @Unique private List<PlayerInfo> phaze$rows = List.of();
    @Unique private int phaze$rowIndex;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void phaze$resetRows(GuiGraphicsExtractor graphics, int width, Scoreboard scoreboard,
                                  Objective objective, CallbackInfo ci) {
        phaze$rowIndex = 0;
    }

    @Inject(method = "getPlayerInfos", at = @At("RETURN"), cancellable = true)
    private void phaze$selfFirst(CallbackInfoReturnable<List<PlayerInfo>> cir) {
        List<PlayerInfo> source = cir.getReturnValue();
        phaze$rows = source == null ? List.of() : source;
        if (!PhazeRuntime.enabled("tab_hud") || !TabSettings.option("Move Self To Top", "Show Self On Top", false)
                || minecraft.player == null) return;
        if (source == null || source.size() < 2) return;
        UUID self = minecraft.player.getUUID();
        int selfIndex = -1;
        for (int i = 0; i < source.size(); i++) {
            PlayerInfo info = source.get(i);
            if (info.getProfile().id().equals(self) || TabSettings.isSelf(info)
                    || info.getTabListDisplayName() != null && TabSettings.containsName(
                    info.getTabListDisplayName().getString(), minecraft.player.getGameProfile().name())) {
                selfIndex = i;
                break;
            }
        }
        if (selfIndex == 0) return;
        List<PlayerInfo> reordered = new ArrayList<>(source);
        if (selfIndex > 0) reordered.add(0, reordered.remove(selfIndex));
        else {
            PlayerInfo own = minecraft.player.connection.getListedOnlinePlayers().stream()
                    .filter(info -> info.getProfile().id().equals(self)).findFirst().orElse(null);
            if (own == null) return;
            reordered.addFirst(own);
            if (reordered.size() > 80) reordered.removeLast();
        }
        phaze$rows = List.copyOf(reordered);
        cir.setReturnValue(phaze$rows);
    }

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void phaze$highlightSelf(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(TabSettings.styleOwnName(info, cir.getReturnValue()));
    }

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void phaze$numericPing(GuiGraphicsExtractor graphics, int slotWidth, int xo, int yo,
                                   PlayerInfo info, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("tab_hud") || !TabSettings.option("Display Ping Number", null, true)) return;
        ci.cancel();
        int ping = info.getLatency();
        if (ping < 0 || TabSettings.option("Hide Ping", null, false)
                || ping > 500 && TabSettings.option("Hide Ping If Over 500", null, false)) return;
        int color = 0xFFFFFFFF;
        if (TabSettings.option("Dynamic Ping Number", "Dynamic Ping Color", true)) color = TabSettings.pingColor(ping);
        String text = Integer.toString(ping);
        int x = xo + slotWidth - minecraft.font.width(text) - 1;
        graphics.text(minecraft.font, text, x, yo, HudOverlay.tabColor(color),
                PhazeRuntime.bool("tab_hud", "Ping Number Shadow"));
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;header:Lnet/minecraft/network/chat/Component;"))
    private Component phaze$header(Component header) {
        return PhazeRuntime.enabled("tab_hud") && TabSettings.option("Disable Header", null, false) ? null : header;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;footer:Lnet/minecraft/network/chat/Component;"))
    private Component phaze$footer(Component footer) {
        return PhazeRuntime.enabled("tab_hud") && TabSettings.option("Disable Footer", null, false) ? null : footer;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;onlineMode()Z"))
    private boolean phaze$heads(boolean vanilla) {
        return vanilla && (!PhazeRuntime.enabled("tab_hud") || TabSettings.option("Display Player Head", null, true));
    }

    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 13))
    private int phaze$pingWidth(int vanilla) {
        if (!PhazeRuntime.enabled("tab_hud")) return vanilla;
        if (TabSettings.option("Hide Ping", null, false)) return 2;
        return Math.max(vanilla, minecraft.font.width("000") + 3);
    }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), index = 4)
    private int phaze$headerColor(int vanilla) { return phaze$panelColor("Header Color", vanilla); }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1), index = 4)
    private int phaze$backgroundColor(int vanilla) { return phaze$panelColor("Background Color", vanilla); }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 3), index = 4)
    private int phaze$footerColor(int vanilla) { return phaze$panelColor("Footer Color", vanilla); }

    @Unique
    private int phaze$panelColor(String name, int vanilla) {
        return HudOverlay.tabColor(PhazeRuntime.enabled("tab_hud") ? PhazeRuntime.color("tab_hud", name, vanilla) : vanilla);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 2))
    private void phaze$rowColor(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2,
                                int color, Operation<Void> original) {
        int index = phaze$rowIndex++;
        if (PhazeRuntime.enabled("tab_hud")) {
            color = TabSettings.option("Use Ping Color For Row", null, false) && index < phaze$rows.size()
                    ? 0x40000000 | TabSettings.pingColor(phaze$rows.get(index).getLatency()) & 0xFFFFFF
                    : PhazeRuntime.color("tab_hud", "Row Color", color);
        }
        original.call(graphics, x1, y1, x2, y2, HudOverlay.tabColor(color));
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private void phaze$nameShadow(GuiGraphicsExtractor graphics, Font font, Component text,
                                  int x, int y, int color, Operation<Void> original) {
        graphics.text(font, text, x, y, HudOverlay.tabColor(color), !PhazeRuntime.enabled("tab_hud")
                || TabSettings.option("Add Shadow for Name", "Text Shadow", true));
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V"))
    private void phaze$fadeHeaderFooter(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence text,
                                        int x, int y, int color, Operation<Void> original) {
        original.call(graphics, font, text, x, y, HudOverlay.tabColor(color));
    }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/PlayerFaceExtractor;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;IIIZZI)V"), index = 7)
    private int phaze$fadeHeads(int color) { return HudOverlay.tabColor(color); }

    @ModifyArg(method = "extractTablistScore", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), index = 4)
    private int phaze$fadeScores(int color) { return HudOverlay.tabColor(color); }
}
