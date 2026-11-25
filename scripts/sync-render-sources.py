"""Carry the original geometry and physics algorithms across named Minecraft APIs."""
from pathlib import Path
import sys

root = Path(__file__).resolve().parents[1]
source = (Path(sys.argv[1]) if len(sys.argv) > 1 else root.parent / "Phaze Client") / "src/main/java/vorga/phazeclient/implement/features/modules/other"
target = root / "src/main/java/vorga/phazeclient/gui26/cosmetics"
common = {
    "package vorga.phazeclient.implement.features.modules.other;": "package vorga.phazeclient.gui26.cosmetics;\n\nimport vorga.phazeclient.gui26.PhazeRuntime;",
    "net.minecraft.client.texture.NativeImage": "com.mojang.blaze3d.platform.NativeImage",
    "net.minecraft.util.Identifier": "net.minecraft.resources.Identifier",
    "net.minecraft.util.math.MathHelper": "net.minecraft.util.Mth",
    "net.minecraft.client.MinecraftClient": "net.minecraft.client.Minecraft",
    "MinecraftClient": "Minecraft",
    "MathHelper": "Mth",
    "client.isOnThread()": "client.isSameThread()",
    "net.minecraft.client.texture.NativeImageBackedTexture": "net.minecraft.client.renderer.texture.DynamicTexture",
    "nibt.getImage()": "nibt.getPixels()",
    ".getInputStream()": ".open()",
    "image.getColorArgb(u, v)": "image.getPixel(u, v)",
    "ThreeDSkins.getInstance() != null ? ThreeDSkins.getInstance().voxelThickness.getValue() : 0.65f": '(float) PhazeRuntime.number("three_d_skins", "Voxel Depth")',
}
for name in ["ThreeDSkinsVoxelizer", "CapePhysicsSimulation", "WavyCapeRenderer"]:
    text = (source / (name + ".java")).read_text(encoding="utf-8")
    replacements = dict(common)
    if name == "WavyCapeRenderer":
        replacements.update({
            "net.minecraft.client.render.OverlayTexture": "net.minecraft.client.renderer.texture.OverlayTexture",
            "net.minecraft.client.render.RenderLayer": "net.minecraft.client.renderer.rendertype.RenderTypes",
            "net.minecraft.client.render.VertexConsumerProvider": "vorga.phazeclient.gui26.cosmetics.CosmeticBufferSource",
            "net.minecraft.client.render.VertexConsumer": "com.mojang.blaze3d.vertex.VertexConsumer",
            "net.minecraft.client.render.entity.state.PlayerEntityRenderState": "net.minecraft.client.renderer.entity.state.AvatarRenderState",
            "net.minecraft.client.util.math.MatrixStack": "com.mojang.blaze3d.vertex.PoseStack",
            "net.minecraft.entity.Entity": "net.minecraft.world.entity.Entity",
            "net.minecraft.util.math.RotationAxis": "com.mojang.math.Axis",
            "MatrixStack": "PoseStack", "VertexConsumerProvider": "CosmeticBufferSource",
            "PlayerEntityRenderState": "AvatarRenderState", "RenderLayer.getEntityCutoutNoCull": "RenderTypes.entityCutoutNoCull",
            "WaveCapes module = WaveCapes.getInstance();": "boolean module = PhazeRuntime.enabled(\"wave_capes\");",
            "module == null || !module.isEnabled()": "!module",
            "state.invisible": "state.isInvisible", "state.capeVisible": "state.showCape",
            "client.world": "client.level", ".getEntityById(": ".getEntity(",
            ".isSubmergedInWater()": ".isUnderWater()",
            "client.getRenderTickCounter().getTickDelta(false)": "client.getDeltaTracker().getGameTimeDeltaPartialTick(false)",
            "entity.getYaw()": "entity.getYRot()", "entity.lastRenderX": "entity.xo", "entity.lastRenderY": "entity.yo", "entity.lastRenderZ": "entity.zo",
            "entity.age": "entity.tickCount", ".getTime()": ".getGameTime()",
            "module.gravity.getValue()": '(float) PhazeRuntime.number("wave_capes", "Gravity")',
            "module.heightMultiplier.getValue()": '(float) PhazeRuntime.number("wave_capes", "Height Drag")',
            "module.strafeMultiplier.getValue()": '(float) PhazeRuntime.number("wave_capes", "Strafe Drag")',
            "state.sneaking": "state.isCrouching", "matrices.push()": "matrices.pushPose()", "matrices.pop()": "matrices.popPose()",
            "matrices.multiply(RotationAxis.POSITIVE_X": "matrices.mulPose(Axis.XP",
            "matrices.multiply(RotationAxis.POSITIVE_Y": "matrices.mulPose(Axis.YP",
            "matrices.peek().getPositionMatrix()": "matrices.last().pose()",
            "WaveCapes module)": "boolean module)", "module.windEffect.isValue()": 'PhazeRuntime.bool("wave_capes", "Wind Ripple")',
            "consumer.vertex(": "consumer.addVertex(", ".color(": ".setColor(", ".texture(": ".setUv(",
            ".overlay(": ".setOverlay(", ".light(": ".setLight(", ".normal(": ".setNormal(",
            "OverlayTexture.DEFAULT_UV": "OverlayTexture.NO_OVERLAY",
        })
    for old, new in replacements.items():
        text = text.replace(old, new)
    if name == "ThreeDSkinsVoxelizer":
        text = text.replace("private static final int CACHE_LIMIT = 128;", "private static final int CACHE_LIMIT = 128;\n    private static float cachedThickness = Float.NaN;")
        text = text.replace("if (skinId == null) return null;", '''if (skinId == null) return null;
        float thickness = (float) PhazeRuntime.number("three_d_skins", "Voxel Depth");
        if (Float.compare(cachedThickness, thickness) != 0) {
            clearCache();
            cachedThickness = thickness;
        }''')
    (target / (name + ".java")).write_text(text, encoding="utf-8")
    print(f"Ported {name}")
