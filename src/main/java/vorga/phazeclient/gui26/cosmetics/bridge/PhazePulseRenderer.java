package vorga.phazeclient.gui26.cosmetics.bridge;

import vorga.phazeclient.gui26.cosmetics.bridge.pulserender.PulseGeoRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import vorga.phazeclient.gui26.cosmetics.CosmeticBufferSource;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Renders remote Pulse states inside Phaze's existing live player matrices. */
public final class PhazePulseRenderer {
    private static final long START_NANOS = System.nanoTime();

    public static void renderBody(PoseStack matrices, CosmeticBufferSource providers,
                                  AvatarRenderState state, int light) {
        AbstractClientPlayer player = remotePlayer(state.id);
        if (player == null || state.isInvisible || state.isSpectator) return;
        float time = time();
        boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.0015;

        renderGeometry(entry(player, CosmeticCategory.BODYWEAR), CosmeticCategory.BODYWEAR,
                matrices, providers, light, state, moving, time);
        renderGeometry(entry(player, CosmeticCategory.WINGS), CosmeticCategory.WINGS,
                matrices, providers, light, state, moving, time);
    }

    public static void renderHead(PoseStack matrices, CosmeticBufferSource providers,
                                  AvatarRenderState state, int light) {
        AbstractClientPlayer player = remotePlayer(state.id);
        if (player == null || state.isInvisible || state.isSpectator) return;
        CosmeticEntry entry = entry(player, CosmeticCategory.HAT);
        if (entry == null || entry.kind() != CosmeticKind.GEOMETRY) return;
        matrices.pushPose();
        switch (entry.id()) {
            case 85, 88, 92, 96 -> { }
            case 48, 49, 50, 53, 57 -> matrices.translate(0.0, -0.24, 0.0);
            case 80 -> matrices.translate(0.0, 0.06, 0.0);
            default -> matrices.translate(0.0, -0.15, 0.0);
        }
        PulseGeoRenderer.render(entry, matrices, providers, light,
                state.hasPose(Pose.FALL_FLYING), state.hasPose(Pose.SWIMMING), state.hasPose(Pose.CROUCHING),
                player.getDeltaMovement().horizontalDistanceSqr() > 0.0015, time());
        matrices.popPose();
    }

    private static void renderGeometry(CosmeticEntry entry, CosmeticCategory category,
                                       PoseStack matrices, CosmeticBufferSource providers,
                                       int light, AvatarRenderState state,
                                       boolean moving, float time) {
        if (entry == null || entry.kind() != CosmeticKind.GEOMETRY) return;
        matrices.pushPose();
        if (category == CosmeticCategory.BODYWEAR) matrices.translate(0.0, 0.25, 0.0);
        else if (category == CosmeticCategory.WINGS) matrices.translate(0.0, 0.27, 0.0);
        PulseGeoRenderer.render(entry, matrices, providers, light,
                state.hasPose(Pose.FALL_FLYING), state.hasPose(Pose.SWIMMING), state.hasPose(Pose.CROUCHING), moving, time);
        matrices.popPose();
    }

    private static CosmeticEntry entry(AbstractClientPlayer player, CosmeticCategory category) {
        return CosmeticsSyncService.getInstance().pulseEntryFor(player.getUUID(), category);
    }

    private static AbstractClientPlayer remotePlayer(int entityId) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null
                || !PhazeRuntime.globalBoolean("cosmetics", true)) return null;
        Entity entity = client.level.getEntity(entityId);
        if (!(entity instanceof AbstractClientPlayer player) || player == client.player) return null;
        return player;
    }

    private static float time() {
        return (float) ((System.nanoTime() - START_NANOS) / 1_000_000_000.0);
    }

    private PhazePulseRenderer() { }
}
