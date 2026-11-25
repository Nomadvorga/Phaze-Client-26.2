package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.hud.HudOverlay;

import java.util.Map;
import java.util.UUID;

/** Retains vanilla sprite extraction, including resource-pack and notched-bar support. */
@Mixin(BossHealthOverlay.class)
abstract class BossBarSettingsMixin {
    @Shadow @Final public Map<UUID, LerpingBossEvent> events;
    @Shadow @Final private static Identifier[] BAR_PROGRESS_SPRITES;

    @Invoker("extractBar")
    protected abstract void phaze$extractBar(GuiGraphicsExtractor graphics, int x, int y, BossEvent event);

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void phaze$customizeBossBars(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!PhazeRuntime.enabled("bossbar_tweaker")) return;
        HudOverlay.extractBossBars(graphics, events.values(), this::phaze$extractBar);
        ci.cancel();
    }

    @WrapOperation(method = "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;I[Lnet/minecraft/resources/Identifier;[Lnet/minecraft/resources/Identifier;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"))
    private void phaze$tintProgress(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
                                    int spriteWidth, int spriteHeight, int textureX, int textureY,
                                    int x, int y, int width, int height, Operation<Void> original,
                                    @Local(argsOnly = true, ordinal = 0) Identifier[] sprites) {
        if (!PhazeRuntime.enabled("bossbar_tweaker") || sprites != BAR_PROGRESS_SPRITES) {
            original.call(graphics, pipeline, sprite, spriteWidth, spriteHeight, textureX, textureY, x, y, width, height);
            return;
        }
        for (Identifier vanilla : BAR_PROGRESS_SPRITES) {
            if (vanilla.equals(sprite)) {
                sprite = BAR_PROGRESS_SPRITES[BossEvent.BossBarColor.WHITE.ordinal()];
                break;
            }
        }
        graphics.blitSprite(pipeline, sprite, spriteWidth, spriteHeight, textureX, textureY,
                x, y, width, height, HudOverlay.bossBarFillColor());
    }
}
