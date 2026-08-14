package vorga.phazeclient.gui26.render;

/** Render-thread context used while vanilla submits living-entity feature layers. */
public final class HitColorContext {
    private static int overlay;
    private static boolean active;

    private HitColorContext() {
    }

    public static void begin(int packedOverlay) {
        overlay = packedOverlay;
        active = true;
    }

    public static void end() {
        active = false;
    }

    public static boolean active() {
        return active;
    }

    public static int overlay() {
        return overlay;
    }
}
