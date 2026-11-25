package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.packs.PackPreviewRenderer;

@Mixin(PackSelectionScreen.class)
abstract class PackOrganizerScreenMixin extends Screen {
    @Shadow @Final private PackSelectionModel model;
    @Shadow private Button doneButton;
    @Shadow private EditBox search;
    @Unique private String phaze$query = "";

    protected PackOrganizerScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void phaze$restoreSearch(CallbackInfo ci) {
        PackPreviewRenderer.clear();
        if (search != null) {
            boolean shown = !PhazeRuntime.enabled("pack_organizer") || PhazeRuntime.bool("pack_organizer", "Search Bar");
            search.visible = search.active = shown;
            if (shown) search.setValue(phaze$query);
        }
    }

    @Inject(method = "populateLists", at = @At("TAIL"))
    private void phaze$selectionSurvivesFiltering(PackSelectionModel.EntryBase transferred, CallbackInfo ci) {
        if (doneButton != null) doneButton.active = model.getSelected().findAny().isPresent();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (search != null) phaze$query = search.getValue();
        if (PhazeRuntime.enabled("pack_organizer") && PhazeRuntime.bool("pack_organizer", "Pack Previews")) PackPreviewRenderer.beginFrame();
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void removed() {
        PackPreviewRenderer.clear();
        super.removed();
    }
}
