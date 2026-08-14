package vorga.phazeclient.gui26.cosmetics.bridge;

import vorga.phazeclient.gui26.cosmetics.bridge.pulserender.PulseGeoRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import vorga.phazeclient.gui26.cosmetics.RecordingBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.LightLayer;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.PhazeRuntime;

/** Camera-relative world pass for remote Pulse pets. */
public final class PhazePulsePetRenderer {
    private static final long START_NANOS = System.nanoTime();
    private static boolean registered;

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null
                    || !PhazeRuntime.globalBoolean("cosmetics", true)) return;
            for (AbstractClientPlayer player : client.level.players()) {
                if (player != client.player) render(ctx, client, player);
            }
        });
    }

    private static void render(LevelRenderContext ctx, Minecraft client, AbstractClientPlayer player) {
        CosmeticEntry entry = CosmeticsSyncService.getInstance()
                .pulseEntryFor(player.getUUID(), CosmeticCategory.PET);
        if (entry == null || entry.kind() != CosmeticKind.GEOMETRY) return;
        ParsedCosmeticModel model = CosmeticModelLoader.get(entry);
        if (model == null) return;
        float tickDelta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 pos = player.getPosition(tickDelta);
        Vec3 camera = client.gameRenderer.mainCamera().position();
        PoseStack matrices = new PoseStack();
        matrices.pushPose();
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        matrices.mulPose(Axis.YP.rotationDegrees(-player.getViewYRot(tickDelta)));
        matrices.translate(model.globalOffset.x(), player.getBbHeight() - model.globalOffset.y(), model.globalOffset.z());
        if (entry.id() == 132) matrices.translate(0.0, -2.0, 0.0);
        RecordingBufferSource buffers = new RecordingBufferSource();
        int blockLight = client.level.getBrightness(LightLayer.BLOCK, player.blockPosition());
        int skyLight = client.level.getBrightness(LightLayer.SKY, player.blockPosition());
        int light = (blockLight << 4) | (skyLight << 20);
        PulseGeoRenderer.renderPet(entry, matrices, buffers, light,
                player.isFallFlying(), player.isSwimming(), player.isShiftKeyDown(),
                PetMovementTracker.isMoving(player),
                (float) ((System.nanoTime() - START_NANOS) / 1_000_000_000.0));
        matrices.popPose();
        buffers.flush(ctx.submitNodeCollector());
    }

    private PhazePulsePetRenderer() { }
}
