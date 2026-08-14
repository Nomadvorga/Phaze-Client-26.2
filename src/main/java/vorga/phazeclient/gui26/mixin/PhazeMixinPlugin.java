package vorga.phazeclient.gui26.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Selects renderer-specific mixins before target classes are transformed. */
public final class PhazeMixinPlugin implements IMixinConfigPlugin {
    private boolean sodiumLoaded;

    /**
     * Mixins whose targets live in the Sodium jar. Skipping them keeps a
     * vanilla-renderer install from hitting a NoClassDefFoundError while the
     * mixin config is prepared.
     */
    private static final Set<String> SODIUM_ONLY = Set.of(
            "vorga.phazeclient.gui26.mixin.sodium.SodiumBlockWorldColorMixin",
            "vorga.phazeclient.gui26.mixin.sodium.SodiumFluidWorldColorMixin",
            "vorga.phazeclient.gui26.mixin.sodium.SodiumGlChunkAnimatorMixin",
            "vorga.phazeclient.gui26.mixin.sodium.SodiumVkChunkAnimatorMixin",
            "vorga.phazeclient.gui26.mixin.sodium.SodiumUniformBufferAnimatorMixin"
    );

    @Override
    public void onLoad(String mixinPackage) {
        sodiumLoaded = FabricLoader.getInstance().isModLoaded("sodium");
    }

    @Override public String getRefMapperConfig() { return null; }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!sodiumLoaded && SODIUM_ONLY.contains(mixinClassName)) {
            return false;
        }
        // Sodium replaces prepareChunkRenders with a merged method. Mixin
        // explicitly forbids ModifyArgs into that merged body, even with
        // require=0. Only the vanilla uniform hook is renderer-specific.
        // Disable only the vanilla LevelRenderer hook. Using endsWith here
        // also matched SodiumGlChunkAnimatorMixin and
        // SodiumVkChunkAnimatorMixin, silently disabling the two hooks that
        // are supposed to provide the animation when Sodium is installed.
        return !(sodiumLoaded && mixinClassName.equals(
                "vorga.phazeclient.gui26.mixin.ChunkAnimatorMixin"));
    }

    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass,
                                   String mixinClassName, IMixinInfo mixinInfo) { }
    @Override public void postApply(String targetClassName, ClassNode targetClass,
                                    String mixinClassName, IMixinInfo mixinInfo) { }
}
