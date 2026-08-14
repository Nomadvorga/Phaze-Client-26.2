package vorga.phazeclient.gui26;

import java.util.HashMap;
import java.util.Map;

/** Small frame-rate independent animation store used by every legacy widget. */
final class UiMotion {
    private final Map<String, Float> values = new HashMap<>();
    private long lastFrame = System.nanoTime();
    private float delta = 1.0F / 60.0F;

    void beginFrame() {
        long now = System.nanoTime();
        // Never impose a minimum frame duration: at 1000+ FPS that made every
        // rendered frame advance animations as if it lasted 1/240 second.
        // Only cap long stalls so a hitch cannot instantly finish every track.
        delta = Math.min(0.05F, Math.max(0.000001F, (now - lastFrame) / 1_000_000_000.0F));
        lastFrame = now;
    }

    float to(String key, float target, float speed) {
        float current = values.getOrDefault(key, 0.0F);
        float factor = 1.0F - (float) Math.exp(-speed * delta);
        current += (target - current) * factor;
        if (Math.abs(target - current) < 0.001F) current = target;
        values.put(key, current);
        return current;
    }

    float linear(String key, float target, float seconds) {
        float current = values.getOrDefault(key, target > 0.0F ? 0.0F : 1.0F);
        float step = delta / Math.max(0.001F, seconds);
        if (current < target) current = Math.min(target, current + step);
        else current = Math.max(target, current - step);
        values.put(key, current);
        return current;
    }

    float get(String key) {
        return values.getOrDefault(key, 0.0F);
    }

    void set(String key, float value) {
        values.put(key, value);
    }
}
