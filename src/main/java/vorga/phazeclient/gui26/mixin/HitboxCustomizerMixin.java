package vorga.phazeclient.gui26.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;

@Mixin(EntityHitboxDebugRenderer.class)
abstract class HitboxCustomizerMixin {
    @Unique private Entity phaze$currentEntity;

    @Inject(method = "showHitboxes", at = @At("HEAD"))
    private void phaze$captureEntity(Entity entity, float partialTick, boolean serverEntity, CallbackInfo ci) {
        phaze$currentEntity = entity;
    }

    @Redirect(method = "showHitboxes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gizmos/GizmoStyle;stroke(I)Lnet/minecraft/gizmos/GizmoStyle;",
            ordinal = 0))
    private GizmoStyle phaze$customHitboxStyle(int vanillaColor) {
        if (!PhazeRuntime.enabled("hitboxcustomizer")) return GizmoStyle.stroke(vanillaColor);
        Minecraft minecraft = Minecraft.getInstance();
        boolean lookedAt = PhazeRuntime.bool("hitboxcustomizer", "Change Color When Looking on Entity")
                && minecraft.hitResult instanceof EntityHitResult hit
                && hit.getEntity() == phaze$currentEntity;
        int stroke = lookedAt
                ? PhazeRuntime.color("hitboxcustomizer", "Reach Color", 0xFFFF3030)
                : PhazeRuntime.color("hitboxcustomizer", "Hitbox Color", 0xFFFFFFFF);
        float width = Math.max(.1F, (float)PhazeRuntime.number("hitboxcustomizer", "Outline Thickness"));
        if (!PhazeRuntime.bool("hitboxcustomizer", "Fill")) return GizmoStyle.stroke(stroke, width);
        float opacity = Math.max(0.0F, Math.min(1.0F,
                (float)PhazeRuntime.number("hitboxcustomizer", "Opacity")));
        int fillAlpha = Math.round(((stroke >>> 24) & 255) * opacity);
        int fill = fillAlpha << 24 | stroke & 0x00FFFFFF;
        return GizmoStyle.strokeAndFill(stroke, width, fill);
    }

    @WrapWithCondition(method = "showHitboxes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gizmos/Gizmos;arrow(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;I)Lnet/minecraft/gizmos/GizmoProperties;",
            ordinal = 0))
    private boolean phaze$showEyeLine(Vec3 from, Vec3 to, int color) {
        return !PhazeRuntime.enabled("hitboxcustomizer")
                || PhazeRuntime.bool("hitboxcustomizer", "Show Eye Line");
    }
}
