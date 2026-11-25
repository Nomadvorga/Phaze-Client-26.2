package vorga.phazeclient.gui26;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Retains the original cooldown duration without accessing 26.2 private fields. */
public final class CooldownTracker {
    private static final Map<ItemCooldowns, Map<Identifier, Integer>> DURATIONS = new WeakHashMap<>();

    private CooldownTracker() {
    }

    public static synchronized void started(ItemCooldowns owner, Identifier group, int ticks) {
        if (ticks <= 0) { ended(owner, group); return; }
        DURATIONS.computeIfAbsent(owner, ignored -> new HashMap<>()).put(group, ticks);
    }

    public static synchronized void ended(ItemCooldowns owner, Identifier group) {
        Map<Identifier, Integer> durations = DURATIONS.get(owner);
        if (durations == null) return;
        durations.remove(group);
        if (durations.isEmpty()) DURATIONS.remove(owner);
    }

    public static synchronized float remainingTicks(ItemCooldowns owner, ItemStack stack, float partialTick) {
        Map<Identifier, Integer> durations = DURATIONS.get(owner);
        if (durations == null) return 0.0F;
        Integer duration = durations.get(owner.getCooldownGroup(stack));
        return duration == null ? 0.0F : owner.getCooldownPercent(stack, partialTick) * duration;
    }
}
