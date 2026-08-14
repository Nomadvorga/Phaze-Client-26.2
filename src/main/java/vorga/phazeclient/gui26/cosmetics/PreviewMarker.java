package vorga.phazeclient.gui26.cosmetics;

import org.jspecify.annotations.Nullable;

/**
 * Carries the cosmetic a GUI preview wants to show on the entity render state
 * it is about to submit.
 *
 * <p>1.21.4 could wrap the whole preview draw in a thread-local because the
 * entity was rendered inline. 26.2 defers a GUI entity to the
 * picture-in-picture pass, long after the screen finished extracting, so the
 * selection has to travel with the render state instead.
 */
public interface PreviewMarker {
    @Nullable String phaze$previewSelection();

    void phaze$previewSelection(@Nullable String selection);

    float phaze$previewYaw();

    void phaze$previewYaw(float yaw);

    float phaze$previewAlpha();

    void phaze$previewAlpha(float alpha);
}
