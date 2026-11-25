package vorga.phazeclient.gui26;

/** One integrated texture clock shared by item, entity and armor foil passes. */
public final class GlintColorizer26 {
    private static boolean active;
    private static long previousRealMs;
    private static long textureMs;
    private static double fractionalMs;
    private static double previousSpeed;

    private GlintColorizer26() { }

    public static long textureTime(long realMs) {
        if (!PhazeRuntime.enabled("glint_colorizer")) {
            active = false;
            return realMs;
        }
        double speed = PhazeRuntime.number("glint_colorizer", "Speed");
        speed = Double.isFinite(speed) ? Math.max(.2, Math.min(4, speed)) : 1;
        if (!active) {
            active = true;
            previousRealMs = textureMs = realMs;
            fractionalMs = 0;
        } else if (realMs > previousRealMs) {
            double elapsed = (realMs - previousRealMs) * previousSpeed + fractionalMs;
            long whole = (long)elapsed;
            textureMs += whole;
            fractionalMs = elapsed - whole;
            previousRealMs = realMs;
        }
        previousSpeed = speed;
        return textureMs;
    }

    public static int color() {
        return switch (PhazeRuntime.text("glint_colorizer", "Mode")) {
            case "Turquoise" -> 0xFF00FFCC;
            case "Golden" -> 0xFFFFD700;
            case "Ruby" -> 0xFFFF3366;
            case "Rainbow" -> {
                double cycle = 5000 / Math.max(.2, PhazeRuntime.number("glint_colorizer", "Speed"));
                yield java.awt.Color.HSBtoRGB((float)((System.currentTimeMillis() % (long)cycle) / cycle), .85F, 1);
            }
            default -> PhazeRuntime.color("glint_colorizer", "Color", 0xFF00FFCC);
        };
    }
}
