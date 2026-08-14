package vorga.phazeclient.gui26;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;

public final class RenderTweaksHooks {
    private RenderTweaksHooks() {
    }

    public static boolean hideParticle(ParticleOptions options) {
        if (!PhazeRuntime.enabled("no_render")) return false;
        if (PhazeRuntime.bool("no_render", "Particles")) return true;
        String path = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()).getPath();
        if (matches("Hit Particles", path, "damage", "crit", "enchanted_hit", "sweep_attack")) return true;
        if (matches("Potion Particles", path, "effect", "witch", "infested")) return true;
        if (matches("Break Block Particles", path, "block", "falling_dust", "dust_pillar")) return true;
        if (matches("Splash Potion Particles", path, "splash", "instant_effect")) return true;
        if (matches("Food Particles", path, "item", "spit")) return true;
        return matches("Mace Particles", path, "gust", "smash_attack");
    }

    private static boolean matches(String category, String path, String... fragments) {
        if (!PhazeRuntime.multiContains("no_render", "Particle Types", category)) return false;
        for (String fragment : fragments) if (path.contains(fragment)) return true;
        return false;
    }
}
