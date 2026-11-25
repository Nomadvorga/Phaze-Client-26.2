package vorga.phazeclient.gui26;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Lunar-style grid with independent pairs, so separate strips never join across chunks. */
final class ChunkBorders26 {
    private ChunkBorders26() { }

    static void submit(LevelRenderContext context, Minecraft mc) {
        Vec3 camera = context.levelState().cameraRenderState.pos;
        var entity = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        float x = (float)((Mth.floor(entity.getX()) >> 4 << 4) - camera.x);
        float z = (float)((Mth.floor(entity.getZ()) >> 4 << 4) - camera.z);
        float bottom = (float)(mc.level.getMinY() - camera.y);
        float top = (float)(mc.level.getMaxY() + 1 - camera.y);
        int step = Mth.clamp((int)PhazeRuntime.number("chunk_borders", "Grid Size"), 1, 5);
        boolean inner = PhazeRuntime.bool("chunk_borders", "Inner Corners");
        if (PhazeRuntime.bool("chunk_borders", "Outer Corners")) {
            int color = alpha(PhazeRuntime.color("chunk_borders", "Outer Chunk Corner Color", 0xFFFF0000), .5F);
            float width = width("Outer Corners", 5);
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.linesTranslucent(), (pose, out) -> {
                for (int a = -16; a <= 32; a += 16) for (int b = -16; b <= 32; b += 16) {
                    if (inner && (a == 0 || a == 16) && (b == 0 || b == 16)) continue;
                    line(out, pose, x+a,bottom,z+b,x+a,top,z+b,color,width);
                }
            });
        }
        if (PhazeRuntime.bool("chunk_borders", "Grid")) {
            int color = alpha(PhazeRuntime.color("chunk_borders", "Grid Color", 0xFFFFFF00), 1);
            float width = width("Grid", 1);
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.linesTranslucent(), (pose, out) -> {
                for (int a = step; a < 16; a += step) {
                    line(out,pose,x+a,bottom,z,x+a,top,z,color,width);
                    line(out,pose,x+a,bottom,z+16,x+a,top,z+16,color,width);
                    line(out,pose,x,bottom,z+a,x,top,z+a,color,width);
                    line(out,pose,x+16,bottom,z+a,x+16,top,z+a,color,width);
                }
                for (float y = bottom; y <= top; y += step) perimeter(out,pose,x,y,z,color,width);
            });
        }
        if (inner) {
            int color = alpha(PhazeRuntime.color("chunk_borders", "Inner Chunk Corner Color", 0xFF0000FF), 1);
            float width = width("Inner Corners", 1);
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.linesTranslucent(), (pose, out) -> {
                for (int a = 0; a <= 16; a += 16) for (int b = 0; b <= 16; b += 16)
                    line(out,pose,x+a,bottom,z+b,x+a,top,z+b,color,width);
                for (float y = bottom; y <= top; y += 16) perimeter(out,pose,x,y,z,color,width);
            });
        }
    }

    private static float width(String group, float fallback) {
        String key = switch (group) {
            case "Inner Corners" -> "Inner Line Thickness";
            case "Outer Corners" -> "Outer Line Thickness";
            default -> "Grid Line Thickness";
        };
        Object value = PhazeRuntime.value("chunk_borders", key);
        if (!(value instanceof Number)) value = PhazeRuntime.value("chunk_borders", "Line Thickness");
        return value instanceof Number n ? Mth.clamp(n.floatValue(), 1, 5) : fallback;
    }
    private static int alpha(int color, float scale) {
        int a = color >>> 24; if (a <= 2) a = 255;
        return Math.round(a * scale) << 24 | color & 0xFFFFFF;
    }
    private static void perimeter(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, int color, float width) {
        line(out,pose,x,y,z,x,y,z+16,color,width); line(out,pose,x,y,z+16,x+16,y,z+16,color,width);
        line(out,pose,x+16,y,z+16,x+16,y,z,color,width); line(out,pose,x+16,y,z,x,y,z,color,width);
    }
    static void line(VertexConsumer out, PoseStack.Pose pose, float ax,float ay,float az,float bx,float by,float bz,int color,float width) {
        float dx=bx-ax, dy=by-ay, dz=bz-az, length=Mth.sqrt(dx*dx+dy*dy+dz*dz);
        if (length < 1.0E-6F) return;
        out.addVertex(pose,ax,ay,az).setColor(color).setNormal(pose,dx/length,dy/length,dz/length).setLineWidth(width);
        out.addVertex(pose,bx,by,bz).setColor(color).setNormal(pose,dx/length,dy/length,dz/length).setLineWidth(width);
    }
}
