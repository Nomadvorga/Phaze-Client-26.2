package vorga.phazeclient.gui26;

import java.util.Locale;

/** Shared 1.21.4 interpolation evaluator used by every 26.2 animation. */
public final class AnimationEasing {
    private AnimationEasing() { }

    public static float apply(float value, String name) {
        double p = Math.max(0.0, Math.min(1.0, value));
        String normalized = name == null ? "default" : name.toLowerCase(Locale.ROOT);
        double result = switch (normalized) {
            case "linear" -> p;
            case "smooth", "default" -> p * p * (3.0 - 2.0 * p);
            case "fast" -> 1.0 - Math.pow(1.0 - p, 4.0);
            case "balanced" -> p < .5 ? 4.0 * p * p * p
                    : 1.0 - Math.pow(-2.0 * p + 2.0, 3.0) / 2.0;
            case "back" -> 1.0 + 2.70158 * Math.pow(p - 1.0, 3.0)
                    + 1.70158 * Math.pow(p - 1.0, 2.0);
            case "overshoot" -> 2.70158 * p * p * p - 1.70158 * p * p;
            case "elastic" -> p == 0.0 || p == 1.0 ? p
                    : Math.pow(2.0, -10.0 * p)
                    * Math.sin((p * 10.0 - .75) * (2.0 * Math.PI / 3.0)) + 1.0;
            case "bounce" -> bounce(p);
            case "ease out" -> 1.0 - Math.pow(1.0 - p, 3.0);
            case "spring" -> 1.0 - Math.cos(p * Math.PI * 4.5) * Math.exp(-6.0 * p);
            case "decelerate" -> p * (2.0 - p);
            default -> p * p * (3.0 - 2.0 * p);
        };
        return (float)result;
    }

    private static double bounce(double p) {
        double n = 7.5625;
        double d = 2.75;
        if (p < 1.0 / d) return n * p * p;
        if (p < 2.0 / d) { p -= 1.5 / d; return n * p * p + .75; }
        if (p < 2.5 / d) { p -= 2.25 / d; return n * p * p + .9375; }
        p -= 2.625 / d;
        return n * p * p + .984375;
    }
}
