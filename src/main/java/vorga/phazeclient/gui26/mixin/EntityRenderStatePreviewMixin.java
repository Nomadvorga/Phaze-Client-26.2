package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import vorga.phazeclient.gui26.cosmetics.PreviewMarker;

/** Adds the cosmetics preview selection to avatar render states. */
@Mixin(AvatarRenderState.class)
abstract class EntityRenderStatePreviewMixin implements PreviewMarker {
    @Unique
    private @Nullable String phaze$previewSelection;
    @Unique
    private float phaze$previewYaw;
    @Unique
    private float phaze$previewAlpha = 1.0F;

    @Override
    public @Nullable String phaze$previewSelection() {
        return phaze$previewSelection;
    }

    @Override
    public void phaze$previewSelection(@Nullable String selection) {
        this.phaze$previewSelection = selection;
    }

    @Override
    public float phaze$previewYaw() {
        return phaze$previewYaw;
    }

    @Override
    public void phaze$previewYaw(float yaw) {
        this.phaze$previewYaw = yaw;
    }

    @Override
    public float phaze$previewAlpha() {
        return phaze$previewAlpha;
    }

    @Override
    public void phaze$previewAlpha(float alpha) {
        this.phaze$previewAlpha = Math.max(0.0F, Math.min(1.0F, alpha));
    }
}
