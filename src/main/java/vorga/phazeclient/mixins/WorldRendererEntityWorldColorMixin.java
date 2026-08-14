package vorga.phazeclient.mixins;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.api.system.colorcorrection.WorldColorCorrectionController;
import vorga.phazeclient.api.system.colorcorrection.WorldColorRenderHelper;

/**
 * Wrapped the {@code VertexConsumerProvider} handed to a single entity's
 * draw so every vertex it emitted came out tinted by the PLAYERS or
 * ENTITIES colour-correction target.
 *
 * <h3>1.21.11 port note - this mixin is inert</h3>
 * TODO(1.21.11): {@code WorldRenderer.renderEntity(Entity, double,
 * double, double, float, MatrixStack, VertexConsumerProvider)} no longer
 * exists. 1.21.11 split entity drawing into a state-fill pass
 * ({@code fillEntityRenderStates}) and a submit pass
 * ({@code pushEntityRenders(MatrixStack, WorldRenderState,
 * OrderedRenderCommandQueue)}) that hands work to {@code RenderDispatcher}.
 * There is no longer a per-entity call carrying a
 * {@code VertexConsumerProvider}: the submit pass runs once per frame and
 * takes an {@code OrderedRenderCommandQueue}, which is not a
 * {@code VertexConsumerProvider} and therefore cannot be fed to
 * {@link WorldColorRenderHelper#tintProvider}.
 *
 * <p>The feature itself is not lost. Per-entity scoping now comes from
 * the entity renderers themselves, which still receive a real
 * {@code VertexConsumerProvider}; that is where the PLAYERS / ENTITIES
 * target is pushed and where the tint is applied.
 *
 * <p>Kept with an explicit {@code require = 0} rather than deleted so the
 * classification (player vs. other entity) stays on record for whoever
 * reinstates a dispatcher-level hook.
 */
@Mixin(LevelRenderer.class)
public abstract class WorldRendererEntityWorldColorMixin {
    // TODO(1.21.11): target method "renderEntity" is gone - see class javadoc.
    // require = 0 keeps this a no-op instead of a load-time failure.
    @ModifyVariable(method = "renderEntity", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private MultiBufferSource phaze$wrapEntityProvider(MultiBufferSource original, Entity entity) {
        if (entity == null) {
            return original;
        }

        WorldColorCorrectionController.Target target =
                entity instanceof Player
                        ? WorldColorCorrectionController.Target.PLAYERS
                        : WorldColorCorrectionController.Target.ENTITIES;
        return WorldColorRenderHelper.shouldWrapEntityProvider(target)
                ? WorldColorRenderHelper.tintProvider(original, target)
                : original;
    }
}
