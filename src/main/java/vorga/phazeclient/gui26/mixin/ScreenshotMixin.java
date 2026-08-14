package vorga.phazeclient.gui26.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
    @ModifyVariable(method = "takeScreenshot(Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private static Consumer<NativeImage> phaze$copyScreenshot(Consumer<NativeImage> original) {
        return image -> {
            if (PhazeRuntime.enabled("chat_helper") && PhazeRuntime.bool("chat_helper", "Screencopy")) copy(image);
            original.accept(image);
        };
    }

    private static void copy(NativeImage nativeImage) {
        try {
            int width = nativeImage.getWidth();
            int height = nativeImage.getHeight();
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int abgr = nativeImage.getPixel(x, y);
                int argb = abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | (abgr >>> 16 & 0xFF);
                image.setRGB(x, y, argb);
            }
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageTransfer(image), null);
        } catch (Throwable ignored) { }
    }

    private record ImageTransfer(Image image) implements Transferable {
        @Override public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.imageFlavor}; }
        @Override public boolean isDataFlavorSupported(DataFlavor flavor) { return DataFlavor.imageFlavor.equals(flavor); }
        @Override public Object getTransferData(DataFlavor flavor) { return image; }
    }
}
