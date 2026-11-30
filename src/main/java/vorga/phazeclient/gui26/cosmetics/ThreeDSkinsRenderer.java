package vorga.phazeclient.gui26.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.List;

/** Original extruded skin mesh attached to the animated 26.2 player model. */
public final class ThreeDSkinsRenderer {
    private ThreeDSkinsRenderer() { }

    private static ThreeDSkinsVoxelizer.BakedSkinLayers layers(AvatarRenderState state) {
        if (!PhazeRuntime.enabled("three_d_skins") || state.isInvisible || state.isSpectator) return null;
        Minecraft client = Minecraft.getInstance();
        boolean self = client.player != null && client.player.getId() == state.id;
        if (!self) {
            if (!PhazeRuntime.bool("three_d_skins", "Show Others")) return null;
            if (client.player != null) {
                double max = PhazeRuntime.number("three_d_skins", "Max Distance");
                double dx = client.player.getX() - state.x;
                double dy = client.player.getY() - state.y;
                double dz = client.player.getZ() - state.z;
                if (dx * dx + dy * dy + dz * dz > max * max) return null;
            }
        }
        return state.skin == null ? null : ThreeDSkinsVoxelizer.get(state.skin.body().texturePath());
    }

    /** Called after setupAnim on every replay, so visibility cannot leak between players. */
    public static void hideFlatLayers(PlayerModel model, AvatarRenderState state) {
        var skin = layers(state);
        if (skin == null || !skin.hasAny()) return;
        boolean slim = state.skin.model() == PlayerModelType.SLIM;
        if (enabled("3D Hat") && !skin.hat.isEmpty()) model.hat.visible = false;
        if (enabled("3D Jacket") && !skin.jacket.isEmpty()) model.jacket.visible = false;
        if (enabled("3D Sleeves")) {
            if (!(slim ? skin.leftSleeveSlim : skin.leftSleeveWide).isEmpty()) model.leftSleeve.visible = false;
            if (!(slim ? skin.rightSleeveSlim : skin.rightSleeveWide).isEmpty()) model.rightSleeve.visible = false;
        }
        if (enabled("3D Pants")) {
            if (!skin.leftPants.isEmpty()) model.leftPants.visible = false;
            if (!skin.rightPants.isEmpty()) model.rightPants.visible = false;
        }
    }

    public static void submit(PlayerModel model, AvatarRenderState state, PoseStack pose, CosmeticBufferSource buffers) {
        var skin = layers(state);
        if (skin == null || !skin.hasAny()) return;
        // Model submissions are deferred in 26.2. Capture vertices now against
        // this player's pose instead of retaining the shared mutable model.
        model.setupAnim(state);
        boolean slim = state.skin.model() == PlayerModelType.SLIM;
        VertexConsumer out = buffers.getBuffer(RenderTypes.entityCutout(state.skin.body().texturePath(), false));
        if (enabled("3D Hat") && state.showHat) render(model.head, skin.hat, pose, out, state.lightCoords);
        if (enabled("3D Jacket") && state.showJacket) render(model.body, skin.jacket, pose, out, state.lightCoords);
        if (enabled("3D Sleeves")) {
            if (state.showLeftSleeve) render(model.leftArm, slim ? skin.leftSleeveSlim : skin.leftSleeveWide, pose, out, state.lightCoords);
            if (state.showRightSleeve) render(model.rightArm, slim ? skin.rightSleeveSlim : skin.rightSleeveWide, pose, out, state.lightCoords);
        }
        if (enabled("3D Pants")) {
            if (state.showLeftPants) render(model.leftLeg, skin.leftPants, pose, out, state.lightCoords);
            if (state.showRightPants) render(model.rightLeg, skin.rightPants, pose, out, state.lightCoords);
        }
    }

    private static boolean enabled(String name) {
        return PhazeRuntime.bool("three_d_skins", name);
    }

    private static void render(ModelPart part, List<ThreeDSkinsVoxelizer.VoxelQuad> quads,
                               PoseStack pose, VertexConsumer out, int light) {
        if (quads.isEmpty()) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.scale(1F / 16, 1F / 16, 1F / 16);
        PoseStack.Pose entry = pose.last();
        for (var quad : quads) {
            var normal = quad.normal();
            for (var vertex : quad.vertices()) {
                out.addVertex(entry.pose(), vertex.x(), vertex.y(), vertex.z()).setColor(-1)
                        .setUv(vertex.u(), vertex.v()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(entry, normal.x(), normal.y(), normal.z());
            }
        }
        pose.popPose();
    }
}
