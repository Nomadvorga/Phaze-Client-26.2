package vorga.phazeclient.gui26.waypoints;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import vorga.phazeclient.base.util.Lang;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.time.LocalTime;
import java.util.*;
import java.util.function.Supplier;

/** Saved points, distant projected markers and death points on the 26.2 submit API. */
public final class WaypointRenderer26 {
    private static final RenderType FILLS = type("waypoint_fills", RenderPipelines.DEBUG_FILLED_SNIPPET);
    private static final RenderType LINES = type("waypoint_lines", RenderPipelines.LINES_SNIPPET);
    private static boolean wasDead;
    private static Object deathWorld;
    private static Supplier<List<Waypoint>> sharedPoints = List::of;
    private static List<Waypoint> cachedPoints = List.of();
    private static int cachedVersion = -1;
    private static String cachedWorld, cachedDimension;
    private static final Map<Waypoint, Label> labels = new HashMap<>();

    private WaypointRenderer26() { }
    private record Mark(Waypoint point, double x, double y, double z, double distance, double scale, float fade) { }
    private record Label(int meters, String text, int width) { }

    /** Supply only points and pings in the current server/realm/dimension; immutable snapshots are preferred. */
    public static void sharedPoints(Supplier<List<Waypoint>> source) { sharedPoints = source == null ? List::of : source; }

    private static RenderType type(String name, RenderPipeline.Snippet snippet) {
        RenderPipeline pipeline = RenderPipelines.register(RenderPipeline.builder(snippet)
                .withLocation(Identifier.fromNamespaceAndPath("phaze", "pipeline/" + name))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)).build());
        return RenderType.create("phaze_" + name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            wasDead = false; deathWorld = null;
            WaypointStore.currentWorldKey();
            cachedPoints = List.of(); cachedWorld = cachedDimension = null; cachedVersion = -1; labels.clear();
            return;
        }
        if (deathWorld != mc.level) { wasDead = false; deathWorld = mc.level; }
        boolean dead = mc.player.isDeadOrDying() || mc.player.getHealth() <= 0;
        if (dead && !wasDead && PhazeRuntime.enabled("waypoints") && PhazeRuntime.bool("waypoints", "Death Waypoint")) {
            String world = WaypointStore.currentWorldKey();
            if (world != null) {
                WaypointStore store = WaypointStore.get();
                String prefix = Lang.t("waypoints.death") + " ";
                if (prefix.equals("waypoints.death ")) prefix = Lang.RU.equals(Lang.getActive()) ? "Смерть " : "Death ";
                final String deathPrefix = prefix;
                List<Waypoint> deaths = store.list(world).stream().filter(p -> p.messageId() == 0
                        && (p.name().matches("Death \\d{2}:\\d{2}") || p.name().matches("Смерть \\d{2}:\\d{2}")
                        || (p.name().startsWith(deathPrefix) && p.name().length() == deathPrefix.length() + 5))).toList();
                int remove = Math.max(deaths.size() - 4, store.isFull(world) && !deaths.isEmpty() ? 1 : 0);
                for (int i = 0; i < remove; i++) store.remove(world, deaths.get(i).id());
                LocalTime now = LocalTime.now();
                store.put(world, new Waypoint(0, prefix + String.format(Locale.ROOT,"%02d:%02d",now.getHour(),now.getMinute()),
                        mc.level.dimension().identifier().toString(), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                        PhazeRuntime.color("waypoints", "Death Color", 0xFFFF3333), true,true,true,true,System.currentTimeMillis(),0));
            }
        }
        wasDead = dead;
    }

    public static void submit(LevelRenderContext context, Minecraft mc) {
        String dimension = mc.level.dimension().identifier().toString();
        String world = WaypointStore.currentWorldKey();
        WaypointStore store = WaypointStore.get();
        if (store.version() != cachedVersion || !Objects.equals(world,cachedWorld) || !dimension.equals(cachedDimension)) {
            cachedPoints = store.snapshot(world, dimension); cachedVersion = store.version();
            cachedWorld = world; cachedDimension = dimension; labels.clear();
        }
        ArrayList<Waypoint> points = new ArrayList<>();
        if (PhazeRuntime.enabled("waypoints")) points.addAll(cachedPoints);
        if (PhazeRuntime.bool("waypoints", "Chat Waypoints")) points.addAll(sharedPoints.get());
        if (points.isEmpty()) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        double max = Math.max(100, PhazeRuntime.number("waypoints", "Max Distance"));
        // Leave headroom before the far clip, preserving distant marker projection in every axis.
        double limit = Math.max(48, mc.options.getEffectiveRenderDistance() * 16.0 * .8);
        ArrayList<Mark> frame = new ArrayList<>(points.size());
        for (Waypoint p : points) {
            if (!p.dimension().equals(dimension) || p.displayBits() == 0) continue;
            double distance = mc.player.position().distanceTo(new Vec3(p.blockX()+.5,p.blockY()+.5,p.blockZ()+.5));
            if (distance > max) continue;
            double x=p.blockX()+.5-camera.x, y=p.blockY()+.5-camera.y, z=p.blockZ()+.5-camera.z;
            double cameraDistance=Math.sqrt(x*x+y*y+z*z), t=Math.clamp((cameraDistance-5)/10,0,1);
            frame.add(new Mark(p,x,y,z,distance,cameraDistance > limit ? limit/cameraDistance : 1,(float)(t*t*(3-2*t))));
        }
        if (frame.isEmpty()) return;
        frame.sort(Comparator.comparingDouble(Mark::distance).reversed());
        // Each callback owns a new frame list: later extraction cannot mutate queued geometry.
        double top = mc.level.getMaxY() + 1.0;
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FILLS, (pose,out) -> {
            for (Mark mark : frame) {
                Waypoint p = mark.point;
                if (p.showBeam() && mark.fade > 0 && p.blockY() < top) {
                    double s=mark.scale, x=mark.x*s,z=mark.z*s, horizontal=Math.sqrt(x*x+z*z);
                    double half=Math.max(.05,horizontal*.0016), sx=horizontal < 1.0E-4 ? half : -z/horizontal*half;
                    double sz=horizontal < 1.0E-4 ? 0 : x/horizontal*half;
                    float y0=(float)((p.blockY()-camera.y)*s), y1=(float)((top-camera.y)*s);
                    quad(out,pose,alpha(p.color(),.5F*mark.fade),(float)(x-sx),y0,(float)(z-sz),
                            (float)(x+sx),y0,(float)(z+sz),(float)(x+sx),y1,(float)(z+sz),(float)(x-sx),y1,(float)(z-sz));
                }
                if (p.highlight() && mark.scale == 1) box(out,pose,mark,alpha(p.color(),.5F));
            }
        });
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), LINES, (pose,out) -> {
            for (Mark m : frame) if (m.point.highlight() && m.scale == 1) outline(out,pose,m);
        });
        if (!mc.gui.hud.isHidden()) for (Mark mark : frame) label(context,mc,mark);
        if (labels.size() > 256) labels.keySet().retainAll(points);
    }

    private static void label(LevelRenderContext context, Minecraft mc, Mark m) {
        Waypoint p=m.point;
        if (m.fade <= 0 || (!p.showDistance() && (!p.showText() || p.name().isEmpty()))) return;
        int meters=(int)m.distance;
        Label label=labels.get(p);
        if (label == null || label.meters != meters) {
            String distance="["+meters+"m]", name=p.showText()?p.name():"";
            String text=p.showDistance()?(name.isEmpty()?distance:name+" "+distance):name;
            label=new Label(meters,text,mc.font.width(text)); labels.put(p,label);
        }
        double x=m.x*m.scale,y=(m.y+.5)*m.scale,z=m.z*m.scale;
        float scale=.0032F*(float)Math.max(6,Math.sqrt(x*x+y*y+z*z));
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(x,y,z);
        stack.mulPose(context.levelState().cameraRenderState.orientation); stack.scale(scale,-scale,scale);
        float tx=-label.width/2F,ty=-mc.font.lineHeight-4,left=tx-3,right=-tx+2,upper=ty-2,lower=ty+mc.font.lineHeight+1;
        int border=alpha(p.color(),m.fade),background=alpha(0, .2F*m.fade);
        context.submitNodeCollector().submitCustomGeometry(stack,FILLS,(pose,out)->{
            rect(out,pose,left,upper,right,lower,background);
            rect(out,pose,left,upper,right,upper+.8F,border); rect(out,pose,left,lower-.8F,right,lower,border);
            rect(out,pose,left,upper+.8F,left+.8F,lower-.8F,border); rect(out,pose,right-.8F,upper+.8F,right,lower-.8F,border);
        });
        if (Math.round(m.fade*255) >= 4) context.submitNodeCollector().submitText(stack,tx,ty,
                Component.literal(label.text).getVisualOrderText(),false,Font.DisplayMode.SEE_THROUGH,0xF000F0,alpha(0xFFFFFF,m.fade),0,0);
        stack.popPose();
    }
    private static int alpha(int c,float a) { return Math.round(255*a)<<24 | c&0xFFFFFF; }
    private static void rect(VertexConsumer o,PoseStack.Pose p,float x0,float y0,float x1,float y1,int c) {
        quad(o,p,c,x0,y0,0,x0,y1,0,x1,y1,0,x1,y0,0);
    }
    private static void box(VertexConsumer out,PoseStack.Pose pose,Mark m,int color) {
        float a=(float)(m.x-.502),b=(float)(m.y-.502),c=(float)(m.z-.502),d=(float)(m.x+.502),e=(float)(m.y+.502),f=(float)(m.z+.502);
        quad(out,pose,color,a,b,c,d,b,c,d,b,f,a,b,f); quad(out,pose,color,a,e,c,a,e,f,d,e,f,d,e,c);
        quad(out,pose,color,a,b,c,a,e,c,d,e,c,d,b,c); quad(out,pose,color,a,b,f,d,b,f,d,e,f,a,e,f);
        quad(out,pose,color,a,b,c,a,b,f,a,e,f,a,e,c); quad(out,pose,color,d,b,c,d,e,c,d,e,f,d,b,f);
    }
    private static void outline(VertexConsumer out,PoseStack.Pose pose,Mark m) {
        float a=(float)(m.x-.502),b=(float)(m.y-.502),c=(float)(m.z-.502),d=(float)(m.x+.502),e=(float)(m.y+.502),f=(float)(m.z+.502);
        int col=m.point.color();
        for (float y : new float[]{b,e}) { edge(out,pose,a,y,c,d,y,c,col);edge(out,pose,a,y,f,d,y,f,col);edge(out,pose,a,y,c,a,y,f,col);edge(out,pose,d,y,c,d,y,f,col); }
        edge(out,pose,a,b,c,a,e,c,col);edge(out,pose,d,b,c,d,e,c,col);edge(out,pose,a,b,f,a,e,f,col);edge(out,pose,d,b,f,d,e,f,col);
    }
    private static void edge(VertexConsumer out,PoseStack.Pose pose,float ax,float ay,float az,float bx,float by,float bz,int color) {
        float dx=bx-ax,dy=by-ay,dz=bz-az,len=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        out.addVertex(pose,ax,ay,az).setColor(color).setNormal(pose,dx/len,dy/len,dz/len).setLineWidth(2);
        out.addVertex(pose,bx,by,bz).setColor(color).setNormal(pose,dx/len,dy/len,dz/len).setLineWidth(2);
    }
    private static void quad(VertexConsumer o,PoseStack.Pose p,int c,float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz) {
        o.addVertex(p,ax,ay,az).setColor(c);o.addVertex(p,bx,by,bz).setColor(c);o.addVertex(p,cx,cy,cz).setColor(c);o.addVertex(p,dx,dy,dz).setColor(c);
    }
}
