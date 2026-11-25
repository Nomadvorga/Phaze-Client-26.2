package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vorga.phazeclient.gui26.cosmetics.ThreeDSkinsVoxelizer;

import java.util.concurrent.CompletableFuture;

@Mixin(SkinTextureDownloader.class)
abstract class SkinTextureCaptureMixin {
    @Inject(method = "registerTextureInManager", at = @At("HEAD"))
    private void phaze$captureAlpha(ClientAsset.Texture id, NativeImage image,
                                    CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> cir) {
        ThreeDSkinsVoxelizer.capture(id.texturePath(), image);
    }
}
