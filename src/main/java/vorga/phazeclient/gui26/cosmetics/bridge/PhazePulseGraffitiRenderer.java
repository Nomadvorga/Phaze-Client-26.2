package vorga.phazeclient.gui26.cosmetics.bridge;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Renders shared graffiti received over the existing Phaze event stream. */
public final class PhazePulseGraffitiRenderer {
    private static final double MAX_DISTANCE_SQ = 96.0 * 96.0;
    private static final int MAX_PER_FRAME = 512;
    private static boolean registered;

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null
                    || !PhazeRuntime.globalBoolean("cosmetics", true)) return;
            String serverKey = SharedWorldKey.get(client);
            String dimension = SharedWorldKey.dimension(client);
            if (serverKey == null || dimension == null) return;

            var cameraPos = client.gameRenderer.mainCamera().position();
            Camera camera = new Camera(cameraPos.x, cameraPos.y, cameraPos.z);
            PoseStack matrices = new PoseStack();
            int rendered = 0;
            for (CosmeticsSyncService.PulseGraffiti graffiti
                    : CosmeticsSyncService.getInstance().pulseGraffiti()) {
                if (!serverKey.equals(graffiti.serverKey())
                        || !dimension.equals(graffiti.dimension())) continue;
                BlockPos pos = graffiti.pos();
                if (Vec3.atCenterOf(pos).distanceToSqr(client.player.position()) > MAX_DISTANCE_SQ) continue;
                CosmeticEntry entry = CosmeticCatalog.byId(graffiti.graffitiId());
                if (entry == null || entry.category() != CosmeticCategory.GRAFFITI) continue;
                render(entry, pos, graffiti.face(), matrices, ctx.submitNodeCollector(), camera);
                if (++rendered >= MAX_PER_FRAME) break;
            }
        });
    }

    private static void render(CosmeticEntry entry, BlockPos pos, Direction face,
                               PoseStack matrices, SubmitNodeCollector collector, Camera camera) {
        Identifier texture = entry.textureId();
        if (texture == null) return;
        float aspect = entry.textureWidth() > 0 && entry.textureHeight() > 0
                ? entry.textureWidth() / (float) entry.textureHeight() : 1f;
        float width = aspect >= 1f ? 0.90f : 0.90f * aspect;
        float height = aspect >= 1f ? 0.90f / aspect : 0.90f;
        float cx = pos.getX() + 0.5f, cy = pos.getY() + 0.5f, cz = pos.getZ() + 0.5f;
        float offset = 0.01f;
        float[] u = new float[3], v = new float[]{0f, 1f, 0f};
        switch (face) {
            case NORTH -> { cz -= 0.5f + offset; u[0] = 1f; }
            case SOUTH -> { cz += 0.5f + offset; u[0] = -1f; }
            case EAST -> { cx += 0.5f + offset; u[2] = -1f; }
            case WEST -> { cx -= 0.5f + offset; u[2] = 1f; }
            case UP -> { cy += 0.5f + offset; u[0] = 1f; v = new float[]{0f, 0f, -1f}; }
            case DOWN -> { cy -= 0.5f + offset; u[0] = 1f; v = new float[]{0f, 0f, 1f}; }
        }
        float hu = width / 2f, hv = height / 2f;
        final float fcx = cx, fcy = cy, fcz = cz;
        final float[] fu = u, fv = v;
        matrices.pushPose();
        matrices.translate(-camera.x, -camera.y, -camera.z);
        // entityTranslucentCull is the two-sided pass here; 1.21.4 toggled
        // GL culling by hand around the quad, which the abstract device does
        // not expose because the pipeline owns that state.
        collector.submitCustomGeometry(matrices, RenderTypes.entityTranslucent(texture),
                (pose, consumer) -> {
                    Matrix4f matrix = pose.pose();
                    vertex(consumer, matrix, fcx-fu[0]*hu-fv[0]*hv, fcy-fu[1]*hu-fv[1]*hv, fcz-fu[2]*hu-fv[2]*hv, 0, 1);
                    vertex(consumer, matrix, fcx+fu[0]*hu-fv[0]*hv, fcy+fu[1]*hu-fv[1]*hv, fcz+fu[2]*hu-fv[2]*hv, 1, 1);
                    vertex(consumer, matrix, fcx+fu[0]*hu+fv[0]*hv, fcy+fu[1]*hu+fv[1]*hv, fcz+fu[2]*hu+fv[2]*hv, 1, 0);
                    vertex(consumer, matrix, fcx-fu[0]*hu+fv[0]*hv, fcy-fu[1]*hu+fv[1]*hv, fcz-fu[2]*hu+fv[2]*hv, 0, 0);
                });
        matrices.popPose();
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix,
                               float x, float y, float z, float u, float v) {
        consumer.addVertex(matrix, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
    }

    private record Camera(double x, double y, double z) { }
    private PhazePulseGraffitiRenderer() { }
}
