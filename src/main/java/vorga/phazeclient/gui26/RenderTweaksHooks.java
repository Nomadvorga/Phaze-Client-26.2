package vorga.phazeclient.gui26;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;

public final class RenderTweaksHooks {
    private static int revision = Integer.MIN_VALUE;
    private static int hidden;
    private RenderTweaksHooks() { }

    public static boolean hideParticle(ParticleOptions options) {
        int mask = mask();
        if (mask == 0 || options == null) return false;
        if ((mask & 1) != 0) return true;
        String path = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()).getPath();
        return switch (path) {
            case "damage_indicator", "crit", "enchanted_hit", "sweep_attack" -> (mask & 2) != 0;
            case "entity_effect" -> (mask & 4) != 0;
            case "block", "block_crumble", "falling_dust", "dust_pillar" -> (mask & 8) != 0;
            case "effect", "instant_effect" -> (mask & 16) != 0;
            case "item" -> (mask & 32) != 0;
            default -> (mask & 64) != 0 && (path.contains("gust") || path.contains("wind") || path.equals("smash_attack"));
        };
    }

    public static boolean hideBlockParticles() { return (mask() & (1 | 8)) != 0; }

    private static int mask() {
        int current = PhazeRuntime.revision();
        if (current == revision) return hidden;
        int next = 0;
        if (PhazeRuntime.enabled("no_render")) {
            if (PhazeRuntime.bool("no_render", "Particles")) next |= 1;
            String[] categories = {"Hit Particles", "Potion Particles", "Break Block Particles",
                    "Splash Potion Particles", "Food Particles", "Mace Particles"};
            for (int i=0; i<categories.length; i++) if (PhazeRuntime.multiContains("no_render", "Particle Types", categories[i])) next |= 2 << i;
        }
        hidden = next; revision = current;
        return next;
    }
}
