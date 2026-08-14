package vorga.phazeclient.api.system.colorcorrection;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.IdentityHashMap;
import java.util.Map;

public final class TintingVertexConsumerProvider implements MultiBufferSource {
    private static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");
    private final MultiBufferSource parent;
    private final WorldColorCorrectionController.Target target;
    private final Map<RenderType, VertexConsumer> cache = new IdentityHashMap<>();

    public TintingVertexConsumerProvider(MultiBufferSource parent, WorldColorCorrectionController.Target target) {
        this.parent = parent;
        this.target = target;
    }

    @Override
    public VertexConsumer getBuffer(RenderType layer) {
        if (layer == null) {
            return parent.getBuffer(null);
        }
        return cache.computeIfAbsent(layer, currentLayer -> createConsumer(parent.getBuffer(currentLayer)));
    }

    private VertexConsumer createConsumer(VertexConsumer parentConsumer) {
        // The Sodium fast path is parked under port-staging/ along with the
        // rest of the Sodium compat: this build targets vanilla plus Fabric
        // API only, and the Sodium vertex API it needs is not on the
        // compile classpath. The generic consumer produces identical
        // colours, just without the bulk-transform shortcut.
        return new TintingVertexConsumer(parentConsumer, target);
    }
}
