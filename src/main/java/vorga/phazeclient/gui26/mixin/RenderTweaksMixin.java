package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.RenderTweaksHooks;

public final class RenderTweaksMixin {
    private RenderTweaksMixin() { }

    @Mixin(ParticleEngine.class)
    static abstract class Particles {
        @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
        private void phaze$hideParticles(ParticleOptions options, double x, double y, double z,
                                         double vx, double vy, double vz, CallbackInfoReturnable<Particle> cir) {
            if (RenderTweaksHooks.hideParticle(options)) cir.setReturnValue(null);
        }
    }

    /** Mining particles bypass createParticle and allocate TerrainParticle directly. */
    @Mixin(ClientLevel.class)
    public static abstract class BlockParticles {
        @Inject(method = {"addDestroyBlockEffect", "addBreakingBlockEffect"}, at = @At("HEAD"), cancellable = true)
        private void phaze$skipBlockParticles(CallbackInfo ci) {
            if (RenderTweaksHooks.hideBlockParticles()) ci.cancel();
        }
    }

    @Mixin(ScreenEffectRenderer.class)
    static abstract class ScreenFire {
        @Redirect(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isOnFire()Z"))
        private boolean phaze$hideFire(LocalPlayer player) {
            return player.isOnFire() && !(PhazeRuntime.enabled("no_render") && PhazeRuntime.bool("no_render", "Fire"));
        }
    }

    @Mixin(EntityRenderer.class)
    static abstract class EntityEffects {
        @Inject(method = "extractRenderState", at = @At("TAIL"))
        private void phaze$hideEntityEffects(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
            Minecraft minecraft = Minecraft.getInstance();
            if (PhazeRuntime.enabled("nametag_hud")
                    && PhazeRuntime.bool("nametag_hud", "Hide in F1")
                    && minecraft.gui.hud.isHidden()) {
                state.nameTag = null;
                state.nameTagAttachment = null;
            }
            if (PhazeRuntime.enabled("nametag_hud") && entity == minecraft.player
                    && PhazeRuntime.bool("nametag_hud", "Third Person Nametag")
                    && !minecraft.options.getCameraType().isFirstPerson()
                    && !(PhazeRuntime.bool("nametag_hud", "Hide in F1") && minecraft.gui.hud.isHidden())) {
                state.nameTag = PhazeRuntime.bool("nametag_hud", "Replace Own Name Color")
                        ? net.minecraft.network.chat.Component.literal(entity.getName().getString())
                            .withStyle(style -> style.withColor(PhazeRuntime.globalColor("hudTextColor", 0xFFDFF58A) & 0x00FFFFFF))
                        : entity.getDisplayName();
                state.nameTagAttachment = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, partialTick);
            }
            if (!PhazeRuntime.enabled("no_render")) return;
            if (PhazeRuntime.bool("no_render", "Glowing")) state.outlineColor = 0;
            if (PhazeRuntime.bool("no_render", "Fire")) state.displayFireAnimation = false;
        }
    }
}
