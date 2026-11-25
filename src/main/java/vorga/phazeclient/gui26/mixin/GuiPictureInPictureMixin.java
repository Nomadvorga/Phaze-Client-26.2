package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.cosmetics.CosmeticThumbnails;
import vorga.phazeclient.gui26.hud.PaperDollRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * Registers the cosmetic thumbnail renderer with 26.2's picture-in-picture
 * pass.
 *
 * <p>Vanilla builds an immutable class-to-renderer map from the list handed to
 * the constructor, so extending that list is the only place a mod can add a
 * render state type of its own.
 */
@Mixin(GuiRenderer.class)
abstract class GuiPictureInPictureMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PictureInPictureRenderer<?>> phaze$addCosmeticRenderer(
            List<PictureInPictureRenderer<?>> renderers) {
        List<PictureInPictureRenderer<?>> extended = new ArrayList<>(renderers);
        extended.add(CosmeticThumbnails.createRenderer());
        extended.add(new PaperDollRenderer());
        return extended;
    }
}
