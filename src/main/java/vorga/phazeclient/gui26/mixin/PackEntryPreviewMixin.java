package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.packs.PackPreviewRenderer;

@Mixin(TransferableSelectionList.PackEntry.class)
abstract class PackEntryPreviewMixin {
    @Shadow @Final private PackSelectionModel.Entry pack;

    @Inject(method = "extractContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/StringWidget;setMaxWidth(I)V"), cancellable = true)
    private void phaze$preview(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered,
                               float delta, CallbackInfo ci) {
        if (!hovered || !PhazeRuntime.enabled("pack_organizer")
                || !PhazeRuntime.bool("pack_organizer", "Pack Previews")) return;
        var row = (TransferableSelectionList.PackEntry) (Object) this;
        if (PackPreviewRenderer.render(graphics, pack.getId(), row.getContentX() + 34, row.getContentY(),
                row.getWidth() - 44, 32)) ci.cancel();
    }
}
