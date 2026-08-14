package vorga.phazeclient.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;
import vorga.phazeclient.base.util.PhazeBadgeUtil;
import vorga.phazeclient.api.system.hud.ExordiumAnimationBridge;
import vorga.phazeclient.implement.features.modules.hud.TabHud;
import vorga.phazeclient.implement.features.modules.other.Animations;
import vorga.phazeclient.implement.features.modules.other.NickHider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

@Mixin(PlayerTabOverlay.class)
public class PlayerListHudMixin {
    @Unique
    private boolean phaze$tabTransformPushed = false;

    @ModifyVariable(
            method = "render",
            at = @At("STORE"),
            ordinal = 0
    )
    private List<PlayerInfo> phaze$moveSelfToTop(List<PlayerInfo> original) {
        TabHud tabHud = TabHud.getInstance();
        if (!tabHud.isEnabled() || !tabHud.showSelfOnTop.isValue()) {
            return original;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || original == null || original.size() < 2) {
            return original;
        }

        UUID selfUuid = client.player.getUUID();
        int selfIndex = -1;
        for (int i = 0; i < original.size(); i++) {
            // 1.21.11: authlib 9 made GameProfile a record - getId()/getName() are now id()/name().
            if (original.get(i).getProfile().id().equals(selfUuid)) {
                selfIndex = i;
                break;
            }
        }

        if (selfIndex <= 0) {
            return original;
        }

        List<PlayerInfo> reordered = new ArrayList<>(original);
        PlayerInfo self = reordered.remove(selfIndex);
        reordered.add(0, self);
        return reordered;
    }


    @Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
    private void phaze$renderPingAsNumber(GuiGraphics context, int width, int x, int y, PlayerInfo entry, CallbackInfo ci) {
        TabHud tabHud = TabHud.getInstance();
        if (!tabHud.isEnabled() || !tabHud.displayPingAsNumber.isValue()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) {
            return;
        }

        int ping = Math.max(0, entry.getLatency());
        int color = 0xFFFFFFFF;
        if (tabHud.dynamicPingColor.isValue()) {
            if (ping < 70) color = 0xFF55FF55;
            else if (ping < 150) color = 0xFFFFFF55;
            else if (ping < 300) color = 0xFFFFAA00;
            else color = 0xFFFF5555;
        }

        String text = String.valueOf(ping);
        int textWidth = client.font.width(text);
        int textX = x + width - textWidth - 2;
        ExordiumAnimationBridge.recordTabElement(
                context, textX - 1.0F, y - 1.0F, textX + textWidth + 1.0F, y + 10.0F
        );
        context.drawString(client.font, text, textX, y, phaze$applyTabAlpha(color), tabHud.pingNumberShadow.isValue());
        ci.cancel();
    }

    /**
     * Push a translation matrix at the start of the tab list render so the
     * whole list slides up/down. The offset itself is computed once per
     * frame inside {@link InGameHudTabSlideMixin} so the open and close
     * branches share the same interpolated value.
     *
     * We also flush prior batches before pushing and again at the matching
     * pop so DrawContext doesn't merge our translated text/icons with HUDs
     * rendered immediately before/after the tab list - that's the source
     * of the "text seems to lag behind the background" effect, since text
     * runs through a deferred font batch that previously inherited a stale
     * matrix.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void phaze$resetTabAnimationState(GuiGraphics context, int scaledWindowWidth,
                                              net.minecraft.world.scores.Scoreboard scoreboard,
                                              net.minecraft.world.scores.Objective objective,
                                              CallbackInfo ci) {
        phaze$tabTransformPushed = false;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void phaze$skipInvisibleTabFrame(GuiGraphics context, int scaledWindowWidth,
                                             net.minecraft.world.scores.Scoreboard scoreboard,
                                             net.minecraft.world.scores.Objective objective,
                                             CallbackInfo ci) {
        Animations module = Animations.getInstance();
        if (module == null || !module.isTabSlideEnabled()) {
            return;
        }
        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            return;
        }

        float alpha = module.currentTabAlpha();
        if (alpha <= 0.018F) {
            ci.cancel();
            return;
        }
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",
                    ordinal = 0
            ),
            locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void phaze$pushTabSlide(GuiGraphics context, int scaledWindowWidth,
                                    net.minecraft.world.scores.Scoreboard scoreboard,
                                    net.minecraft.world.scores.Objective objective,
                                    CallbackInfo ci,
                                    List<PlayerInfo> entries,
                                    List<?> scoreEntries,
                                    int emptyWidth,
                                    int maxNameWidth,
                                    int maxScoreWidth,
                                    int totalPlayers,
                                    int rowsPerColumn,
                                    int columns,
                                    boolean showSkins,
                                    int scoreWidth,
                                    int columnWidth,
                                    int left,
                                    int top,
                                    int totalWidth,
                                    List<?> headerLines) {
        Animations module = Animations.getInstance();
        if (module == null || !module.isTabSlideEnabled() || phaze$tabTransformPushed) {
            return;
        }

        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            float pivotX = scaledWindowWidth * 0.5F;
            float pivotY = module.isTabSlideScaleStyle()
                    ? top
                    : top + rowsPerColumn * 9.0F * 0.5F;
            ExordiumAnimationBridge.recordTabGeometry(pivotX, pivotY);
            return;
        }

        context.pose().pushMatrix();
        phaze$tabTransformPushed = true;

        if (module.isTabSlideStyle()) {
            float offsetY = module.currentTabSlideOffset();
            if (offsetY != 0.0F) {
                // 1.21.11: the GUI pose is a Matrix3x2fStack - translate/scale are 2D only.
                // The old Z argument was always 0 here, so nothing is lost.
                context.pose().translate(0.0F, offsetY);
            }
            return;
        }

        float progress = module.currentTabProgress();
        float scale = Math.max(0.01F, progress);
        // Vanilla always centers the final TAB rectangle (including a wider
        // server header/footer) on the screen. "left" only belongs to the
        // player grid calculated before that widening, so combining it with
        // totalWidth shifts the animation pivot to the right on such servers.
        float pivotX = scaledWindowWidth * 0.5F;
        float pivotY = module.isTabSlideScaleStyle()
                ? top
                : top + rowsPerColumn * 9.0F * 0.5F;
        // 1.21.11: Matrix3x2fStack - 2D translate/scale. All three Z/depth arguments were
        // identity (0 / 0 / 1) so this is the same transform, just without the unused axis.
        // NOTE: do NOT collapse this into scaleAround(scale, scale, 1.0F) - that binds to
        // scaleAround(factor, originX, originY) and silently means something else.
        context.pose().translate(pivotX, pivotY);
        context.pose().scale(scale, scale);
        context.pose().translate(-pivotX, -pivotY);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void phaze$popTabSlide(GuiGraphics context, int scaledWindowWidth,
                                   net.minecraft.world.scores.Scoreboard scoreboard,
                                   net.minecraft.world.scores.Objective objective,
                                   CallbackInfo ci) {
        Animations module = Animations.getInstance();
        if (module == null || !module.isTabSlideEnabled() || !phaze$tabTransformPushed) {
            return;
        }
        context.pose().popMatrix();
        phaze$tabTransformPushed = false;
    }

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void phaze$styleOwnName(PlayerInfo entry, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Component> cir) {
        TabHud tabHud = TabHud.getInstance();
        if (!tabHud.isEnabled() || !tabHud.highlightOwn.isValue()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        if (!entry.getProfile().id().equals(client.player.getUUID())) {
            return;
        }

        Component original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        MutableComponent styled = original.copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        cir.setReturnValue(styled);
    }

    /**
     * Rewrite the tab list display name through {@link NickHider} so the
     * configured replacement string surfaces in the vanilla TAB overlay.
     * Chained at RETURN so it observes the value set by
     * {@link #phaze$styleOwnName} - if highlightOwn is on we still want
     * the AQUA/BOLD styling, just with the username swapped to the
     * replacement. {@link NickHider#rewrite} preserves style per-fragment
     * via {@link Component#visit}, so the highlight survives intact.
     *
     * <p>The hider short-circuits when the module is disabled or the
     * decorated name doesn't contain the local username (e.g. a server
     * that hides usernames in tab and only shows ranks), so the per-tick
     * cost on a vanilla server is a single {@code String.contains}.
     */
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void phaze$nickHideTabName(PlayerInfo entry, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Component> cir) {
        NickHider hider = NickHider.getInstance();
        if (hider == null || !hider.isEnabled()) {
            return;
        }
        Component current = cir.getReturnValue();
        Component rewritten = hider.rewrite(current);
        if (rewritten != current) {
            cir.setReturnValue(rewritten);
        }
    }

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void phaze$badgeTabName(PlayerInfo entry, CallbackInfoReturnable<Component> cir) {
        if (entry == null || !PhazeBadgeUtil.isPhazeUser(entry.getProfile().name())) {
            return;
        }

        Component current = cir.getReturnValue();
        if (current != null) {
            int paddingSpaces = phaze$needsExtraNickHiderPadding(entry) ? 3 : 2;
            cir.setReturnValue(PhazeBadgeUtil.withBadgePadding(current, paddingSpaces));
        }
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"
            ),
            require = 0
    )
    private void phaze$fadeTabFill(
            GuiGraphics context,
            int x1,
            int y1,
            int x2,
            int y2,
            int color,
            Operation<Void> operation
    ) {
        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            ExordiumAnimationBridge.recordTabElement(context, x1, y1, x2, y2);
            operation.call(context, x1, y1, x2, y2, color);
            return;
        }
        operation.call(context, x1, y1, x2, y2, phaze$applyTabFillAlpha(color));
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/PlayerFaceRenderer;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;IIIZZI)V"
            ),
            require = 0
    )
    private void phaze$fadeTabPlayerHead(
            GuiGraphics context,
            Identifier texture,
            int x,
            int y,
            int size,
            boolean drawHat,
            boolean upsideDown,
            int color,
            Operation<Void> operation
    ) {
        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            ExordiumAnimationBridge.recordTabElement(context, x, y, x + size, y + size);
        }
        // 1.21.11: the RenderSystem.setShaderColor wrapper this used to sit inside is gone.
        // PlayerSkinDrawer.draw already takes an ARGB tint, which phaze$applyTabAlpha fades.
        operation.call(context, texture, x, y, size, drawHat, upsideDown, phaze$applyTabAlpha(color));
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    // 1.21.11: DrawContext.drawTextWithShadow now returns void (was int).
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
            ),
            require = 0
    )
    private void phaze$drawTabBadge(
            GuiGraphics context,
            Font renderer,
            Component text,
            int x,
            int y,
            int color,
            Operation<Void> operation,
            @Local PlayerInfo entry
    ) {
        ExordiumAnimationBridge.recordTabElement(
                context, x - 3.0F, y - 3.0F, x + renderer.width(text) + 1.0F, y + 10.0F
        );
        int fadedColor = phaze$applyTabAlpha(color);
        if (entry != null && PhazeBadgeUtil.isPhazeUser(entry.getProfile().name())) {
            float size = PhazeBadgeUtil.guiBadgeSize(renderer);
            PhazeBadgeUtil.drawGuiBadge(context, x - 2.5F, y - 2.5F, size, PhazeBadgeUtil.alphaWhite(fadedColor));
        }
        operation.call(context, renderer, text, x, y, fadedColor);
    }

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    // 1.21.11: DrawContext.drawTextWithShadow now returns void (was int).
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V"
            ),
            require = 0
    )
    private void phaze$fadeTabOrderedText(
            GuiGraphics context,
            Font renderer,
            FormattedCharSequence text,
            int x,
            int y,
            int color,
            Operation<Void> operation
    ) {
        ExordiumAnimationBridge.recordTabElement(
                context, x - 1.0F, y - 1.0F, x + renderer.width(text) + 1.0F, y + 10.0F
        );
        operation.call(context, renderer, text, x, y, phaze$applyTabAlpha(color));
    }

    @WrapOperation(
            method = {"renderTablistScore", "renderPingIcon"},
            at = @At(
                    value = "INVOKE",
                    // 1.21.11: drawGuiTexture's first argument is a RenderPipeline value, not a
                    // Function<Identifier, RenderLayer> factory.
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
            ),
            require = 0
    )
    private void phaze$fadeTabGuiTexture(
            GuiGraphics context,
            RenderPipeline pipeline,
            Identifier texture,
            int x,
            int y,
            int width,
            int height,
            Operation<Void> operation
    ) {
        ExordiumAnimationBridge.recordTabElement(context, x, y, x + width, y + height);
        // Was RenderSystem.setShaderColor(1,1,1,alpha) around the draw. There is no global
        // shader colour in 1.21.11, so the fade now rides the ARGB-tint overload of
        // drawGuiTexture (the 6-arg form vanilla calls just forwards -1 as that tint).
        int tint = phaze$applyTabAlpha(0xFFFFFFFF);
        if (tint == 0xFFFFFFFF) {
            operation.call(context, pipeline, texture, x, y, width, height);
        } else {
            context.blitSprite(pipeline, texture, x, y, width, height, tint);
        }
    }

    @WrapOperation(
            method = "renderTablistScore",
            at = @At(
                    value = "INVOKE",
                    // 1.21.11: DrawContext.drawTextWithShadow now returns void (was int).
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
            ),
            require = 0
    )
    private void phaze$fadeTabScoreText(
            GuiGraphics context,
            Font renderer,
            Component text,
            int x,
            int y,
            int color,
            Operation<Void> operation
    ) {
        ExordiumAnimationBridge.recordTabElement(
                context, x - 1.0F, y - 1.0F, x + renderer.width(text) + 1.0F, y + 10.0F
        );
        operation.call(context, renderer, text, x, y, phaze$applyTabAlpha(color));
    }

    private static boolean phaze$needsExtraNickHiderPadding(PlayerInfo entry) {
        NickHider hider = NickHider.getInstance();
        if (hider == null || !hider.isEnabled()) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        return client != null
                && client.player != null
                && entry.getProfile().id().equals(client.player.getUUID());
    }

    @Unique
    private static int phaze$applyTabAlpha(int color) {
        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            return color;
        }
        Animations module = Animations.getInstance();
        if (module == null || !module.isTabSlideEnabled()) {
            return color;
        }
        float alphaMultiplier = module.currentTabAlpha();
        if (alphaMultiplier >= 0.999F) {
            return color;
        }

        int baseAlpha = color >>> 24;
        if (baseAlpha == 0 && (color & 0x00FFFFFF) != 0) {
            baseAlpha = 0xFF;
        }
        int scaledAlpha = Math.max(0, Math.min(255, Math.round(baseAlpha * alphaMultiplier)));
        return (color & 0x00FFFFFF) | (scaledAlpha << 24);
    }

    @Unique
    private static int phaze$applyTabFillAlpha(int color) {
        if (ExordiumAnimationBridge.isCapturingPlayerList()) {
            return color;
        }
        Animations module = Animations.getInstance();
        if (module == null || !module.isTabSlideEnabled()) {
            return color;
        }

        float alphaMultiplier = module.currentTabAlpha();
        if (alphaMultiplier < 0.35F) {
            alphaMultiplier = (alphaMultiplier * alphaMultiplier) / 0.35F;
        }

        int baseAlpha = color >>> 24;
        if (baseAlpha == 0 && (color & 0x00FFFFFF) != 0) {
            baseAlpha = 0xFF;
        }
        int scaledAlpha = Math.max(0, Math.min(255, Math.round(baseAlpha * alphaMultiplier)));
        return (color & 0x00FFFFFF) | (scaledAlpha << 24);
    }

}

