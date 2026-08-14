package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Recolours vanilla's hurt half of the entity overlay texture, as the 1.21.4 client did. */
@Mixin(OverlayTexture.class)
abstract class OverlayTextureMixin {
    @Shadow @Final private DynamicTexture texture;
    @Unique private int phaze$applied = Integer.MIN_VALUE;

    @Inject(method = "getTextureView", at = @At("HEAD"))
    private void phaze$refreshHitColor(CallbackInfoReturnable<GpuTextureView> cir) {
        int pixel = phaze$overlayPixel();
        if (pixel == phaze$applied) return;
        NativeImage image = texture.getPixels();
        if (image == null) return;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 16; x++) image.setPixel(x, y, pixel);
        }
        texture.upload();
        phaze$applied = pixel;
    }

    @Unique
    private static int phaze$overlayPixel() {
        if (!PhazeRuntime.enabled("hitcolor")
                || !PhazeRuntime.bool("hitcolor", "Custom Hit Color")) {
            return -1291911168;
        }
        int argb = PhazeRuntime.color("hitcolor", "Hit Color", 0xFFFF0000);
        int alpha = 255 - (argb >>> 24);
        int red = argb >>> 16 & 255;
        int green = argb >>> 8 & 255;
        int blue = argb & 255;
        // NativeImage's packed pixel order is ABGR. Keep the legacy inverted overlay alpha.
        return alpha << 24 | blue << 16 | green << 8 | red;
    }
}
