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
        DURATIONS.computeIfAbsent(owner, ignored -> new HashMap<>()).put(group, Math.max(1, ticks));
    }

    public static synchronized float remainingTicks(ItemCooldowns owner, ItemStack stack, float partialTick) {
        Map<Identifier, Integer> durations = DURATIONS.get(owner);
        if (durations == null) return 0.0F;
        Integer duration = durations.get(owner.getCooldownGroup(stack));
        return duration == null ? 0.0F : owner.getCooldownPercent(stack, partialTick) * duration;
    }
}
