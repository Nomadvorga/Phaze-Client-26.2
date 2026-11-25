package vorga.phazeclient.gui26;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Exact 1.21.4 FT/HolyWorld helper geometry on the 26.2 render-state API. */
final class AbilityHelperRenderer {
    private static final float[] CIRCLE_X = new float[97];
    private static final float[] CIRCLE_Z = new float[97];
    private static final Geometry CUBE_3 = cube(3.0F);
    private static final Geometry CUBE_30 = cube(30.0F);
    private static final Geometry EXPLOSIVE_SHELL = explosiveShell();
    private static final Geometry EXPLOSIVE_UNDERGROUND = explosiveUnderground();
    private static final BlockPos.MutableBlockPos GROUND_POS = new BlockPos.MutableBlockPos();
    private static Object groundWorld;
    private static long groundTick = Long.MIN_VALUE;
    private static AABB groundBox;
    private static boolean groundResult;
    private static final Map<Integer, SnowballTrail> SNOWBALL_TRAILS = new HashMap<>();
    private static Object trailWorld;

    static {
        for (int i = 0; i < CIRCLE_X.length; i++) {
            double angle = Math.PI * 2.0 * i / (CIRCLE_X.length - 1);
            CIRCLE_X[i] = (float)Math.cos(angle);
            CIRCLE_Z[i] = (float)Math.sin(angle);
        }
    }

    private AbilityHelperRenderer() { }

    static void submit(LevelRenderContext context, Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) return;
        if (PhazeRuntime.enabled("ft_helper")) {
            submitFt(context, minecraft);
            submitSnowballs(context, minecraft);
        } else SNOWBALL_TRAILS.clear();
        if (PhazeRuntime.enabled("holyworld_helper")) submitHolyWorld(context, minecraft);
    }

    private static void submitFt(LevelRenderContext context, Minecraft minecraft) {
        ItemStack held = minecraft.player.getMainHandItem();
        String name = held.getHoverName().getString().toLowerCase(Locale.ROOT);
        Vec3 camera = context.levelState().cameraRenderState.pos;
        int circleColor = color("ft_helper", "Circle Theme Color", "Circle Color Preset");
        int boxColor = color("ft_helper", "Box Theme Color", "Box Color Preset");
        float thicknessSetting = (float)Math.max(.05, PhazeRuntime.number("ft_helper", "Circle Thickness"));

        if (held.is(Items.NETHERITE_SCRAP)) {
            int extent = -1;
            if (selected("ft_helper", "Enabled Abilities", "Dragon Trap")
                    && named(name, PhazeRuntime.text("ft_helper", "Dragon Trap Name"))) extent = 3;
            else if (selected("ft_helper", "Enabled Abilities", "Trapka")
                    && named(name, PhazeRuntime.text("ft_helper", "Trapka Name"))) extent = 1;
            if (extent >= 0) {
                BlockPos p = minecraft.player.blockPosition();
                submitBox(context, new Vec3(p.getX() - extent + .01 - camera.x, p.getY() + .01 - camera.y,
                                p.getZ() - extent + .01 - camera.z),
                        new Vec3(p.getX() + extent + 1 - .01 - camera.x, p.getY() + 3 - .01 - camera.y,
                                p.getZ() + extent + 1 - .01 - camera.z), boxColor, .18F, 2.0F);
                return;
            }
        }

        if (held.is(Items.DRIED_KELP) && selected("ft_helper", "Enabled Abilities", "Plate")
                && named(name, PhazeRuntime.text("ft_helper", "Plate Name"))
                && minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            submitPlate(context, hit, camera, boxColor);
            return;
        }

        boolean largeCircle = (held.is(Items.ENDER_EYE)
                && selected("ft_helper", "Enabled Abilities", "Disorientation")
                && named(name, PhazeRuntime.text("ft_helper", "Disorientation Name")))
                || (held.is(Items.SUGAR) && selected("ft_helper", "Enabled Abilities", "Revealing Dust")
                && named(name, PhazeRuntime.text("ft_helper", "Revealing Dust Name")))
                || (held.is(Items.FIRE_CHARGE) && selected("ft_helper", "Enabled Abilities", "Fire Vortex")
                && named(name, PhazeRuntime.text("ft_helper", "Fire Vortex Name")));
        if (largeCircle) {
            Vec3 p = minecraft.player.getPosition(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            submitFtCircle(context, p.subtract(camera).add(0, .05, 0), 10.0F,
                    thicknessSetting, circleColor);
        } else if (held.is(Items.PHANTOM_MEMBRANE)
                && selected("ft_helper", "Enabled Abilities", "Divine Aura")
                && named(name, PhazeRuntime.text("ft_helper", "Divine Aura Name"))) {
            Vec3 p = minecraft.player.getPosition(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            submitFtCircle(context, p.subtract(camera).add(0, .05, 0), 2.0F,
                    thicknessSetting * .2F, circleColor);
        } else if (held.is(Items.SNOWBALL)
                && selected("ft_helper", "Enabled Abilities", "Freeze Snowball")
                && named(name, PhazeRuntime.text("ft_helper", "Freeze Snowball Name"))) {
            Vec3 hit = snowballImpact(minecraft);
            if (hit != null) {
                submitFtCircle(context, hit.subtract(camera).add(0, .05, 0), 3.5F,
                        thicknessSetting * .35F, circleColor);
            }
        }
    }

    private static Vec3 snowballImpact(Minecraft minecraft) {
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = minecraft.player.getEyePosition(partial);
        Vec3 motion = minecraft.player.getViewVector(partial).scale(1.5);
        Vec3 position = eye;
        for (int step = 0; step < 200; step++) {
            Vec3 next = position.add(motion);
            BlockHitResult hit = minecraft.level.clip(new ClipContext(position, next,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
            motion = motion.scale(.99).add(0, -.03, 0);
            position = next;
            if (next.y < minecraft.level.getMinY() || next.distanceToSqr(eye) > 10_000) break;
        }
        return null;
    }

    private static void submitSnowballs(LevelRenderContext context, Minecraft minecraft) {
        if (trailWorld != minecraft.level) {
            SNOWBALL_TRAILS.clear();
            trailWorld = minecraft.level;
        }
        if (!selected("ft_helper", "Enabled Abilities", "Freeze Snowball")) {
            SNOWBALL_TRAILS.clear();
            return;
        }
        long tick = minecraft.level.getGameTime();
        SNOWBALL_TRAILS.values().removeIf(trail -> !trail.entity.isAlive() || trail.entity.isRemoved());
        String configured = PhazeRuntime.text("ft_helper", "Freeze Snowball Name");
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        int color = color("ft_helper", "Circle Theme Color", "Circle Color Preset");
        float thickness = (float)Math.max(.05, PhazeRuntime.number("ft_helper", "Circle Thickness")) * .35F;
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof Snowball snowball) || !snowball.isAlive()) continue;
            if (!named(snowball.getItem().getHoverName().getString().toLowerCase(Locale.ROOT), configured)
                    && !named(snowball.getName().getString().toLowerCase(Locale.ROOT), configured)) continue;
            SnowballTrail trail = SNOWBALL_TRAILS.computeIfAbsent(snowball.getId(), ignored -> new SnowballTrail(snowball));
            if (trail.tick != tick) {
                Vec3 point = snowball.position();
                if (trail.points.isEmpty() || trail.points.getLast().distanceToSqr(point) > .0001) {
                    trail.points.addLast(point);
                    if (trail.points.size() > 160) trail.points.removeFirst();
                }
                trail.tick = tick;
            }
            submitFtCircle(context, snowball.getPosition(partial).subtract(camera).add(0, .05, 0),
                    3.5F, thickness, color);
            if (trail.points.size() < 2) continue;
            // Snapshot before deferred extraction; trails continue changing on subsequent frames.
            Vec3[] points = trail.points.toArray(Vec3[]::new);
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.linesTranslucent(), (pose, out) -> {
                for (int index = 1; index < points.length; index++) {
                    Vec3 a = points[index - 1].subtract(camera), b = points[index].subtract(camera);
                    float[] av = {(float)a.x, (float)a.y, (float)a.z};
                    float[] bv = {(float)b.x, (float)b.y, (float)b.z};
                    line(out, pose, Edge.of(av, bv), color, 2);
                }
            });
        }
    }

    private static void submitFtCircle(LevelRenderContext context, Vec3 center, float radius,
                                       float thickness, int color) {
        if (PhazeRuntime.bool("ft_helper", "Circle Glow")) {
            float strength = (float)PhazeRuntime.number("ft_helper", "Glow Strength");
            float glowRadius = radius * (1.0F + .2F * Math.min(2.0F, strength));
            int alpha = Mth.clamp(Math.round(80.0F * Math.min(2.0F, strength)), 0, 255);
            submitDisc(context, center, glowRadius, alpha << 24 | color & 0xFFFFFF, color & 0xFFFFFF);
        }
        submitRing(context, center, radius, thickness, color);
    }

    private static void submitPlate(LevelRenderContext context, BlockHitResult hit, Vec3 camera, int color) {
        BlockPos p = hit.getBlockPos();
        Direction side = hit.getDirection();
        double x0, y0, z0, x1, y1, z1;
        switch (side) {
            case UP -> { x0=p.getX()-2; y0=p.getY()+1; z0=p.getZ()-2; x1=p.getX()+3; y1=p.getY()+3; z1=p.getZ()+3; }
            case DOWN -> { x0=p.getX()-2; y0=p.getY()-1; z0=p.getZ()-2; x1=p.getX()+3; y1=p.getY()+1; z1=p.getZ()+3; }
            case NORTH, SOUTH -> { x0=p.getX()-2; y0=p.getY()-2; z0=side==Direction.SOUTH?p.getZ()+1:p.getZ()-1;
                x1=p.getX()+3; y1=p.getY()+3; z1=side==Direction.SOUTH?p.getZ()+3:p.getZ()+1; }
            default -> { x0=side==Direction.EAST?p.getX()+1:p.getX()-1; y0=p.getY()-2; z0=p.getZ()-2;
                x1=side==Direction.EAST?p.getX()+3:p.getX()+1; y1=p.getY()+3; z1=p.getZ()+3; }
        }
        submitBox(context, new Vec3(x0-camera.x,y0-camera.y,z0-camera.z),
                new Vec3(x1-camera.x,y1-camera.y,z1-camera.z), color, .18F, 2.0F);
    }

    private static void submitHolyWorld(LevelRenderContext context, Minecraft minecraft) {
        ItemStack held = minecraft.player.getMainHandItem();
        if (held.isEmpty()) return;
        String name = held.getHoverName().getString().toLowerCase(Locale.ROOT);
        Kind kind = Kind.NONE;
        if (held.is(Items.POPPED_CHORUS_FRUIT) && selected("holyworld_helper", "Enabled Abilities", "Trap")
                && named(name, PhazeRuntime.text("holyworld_helper", "Trap Name"))) kind = Kind.TRAP;
        else if (selected("holyworld_helper", "Enabled Abilities", "Jake's Lamp")
                && named(name, PhazeRuntime.text("holyworld_helper", "Jake's Lamp Name"))) kind = Kind.LAMP;
        else if (selected("holyworld_helper", "Enabled Abilities", "Stun")
                && named(name, PhazeRuntime.text("holyworld_helper", "Stun Name"))) kind = Kind.STUN;
        else if (selected("holyworld_helper", "Enabled Abilities", "Explosive Trap")
                && named(name, PhazeRuntime.text("holyworld_helper", "Explosive Trap Name"))) kind = Kind.EXPLOSIVE;
        if (kind == Kind.NONE) return;

        BlockPos playerBlock = minecraft.player.blockPosition();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        Vec3 center = new Vec3(playerBlock.getX()+.5-camera.x, playerBlock.getY()+1-camera.y,
                playerBlock.getZ()+.5-camera.z);
        int color = color("holyworld_helper", "Theme Color", "Color Preset");
        float opacity = Mth.clamp((float)PhazeRuntime.number("holyworld_helper", "Fill Opacity") / 100.0F, 0, 1);
        switch (kind) {
            case TRAP -> submitGeometry(context, CUBE_3, center.add(0,.5,0), color, opacity);
            case STUN -> submitGeometry(context, CUBE_30, center, color, opacity);
            case LAMP -> {
                Vec3 lamp = new Vec3(center.x, playerBlock.getY()+.05-camera.y, center.z);
                submitDisc(context, lamp, 7.5F, Math.round(opacity*255)<<24 | color&0xFFFFFF, color&0xFFFFFF);
                submitRing(context, lamp, 7.5F, .2F, color);
            }
            case EXPLOSIVE -> submitGeometry(context,
                    isAboveGround(minecraft) ? EXPLOSIVE_SHELL : EXPLOSIVE_UNDERGROUND,
                    center.add(0,0,.5), color, opacity);
            default -> { }
        }
    }

    private static boolean isAboveGround(Minecraft minecraft) {
        AABB box = minecraft.player.getBoundingBox();
        long tick = minecraft.level.getGameTime();
        if (groundWorld == minecraft.level && groundTick == tick && box.equals(groundBox)) return groundResult;
        int minX=Mth.floor(box.minX+.001), maxX=Mth.floor(box.maxX-.001);
        int minZ=Mth.floor(box.minZ+.001), maxZ=Mth.floor(box.maxZ-.001), start=Mth.floor(box.minY)-1;
        double highest = Double.NEGATIVE_INFINITY;
        for (int x=minX;x<=maxX;x++) for (int z=minZ;z<=maxZ;z++) for (int y=start;y>=minecraft.level.getMinY();y--) {
            GROUND_POS.set(x,y,z);
            var shape=minecraft.level.getBlockState(GROUND_POS).getCollisionShape(minecraft.level,GROUND_POS);
            if (!shape.isEmpty()) { highest=Math.max(highest,y+shape.max(Direction.Axis.Y)); break; }
        }
        groundWorld=minecraft.level; groundTick=tick; groundBox=box;
        return groundResult=highest==Double.NEGATIVE_INFINITY || box.minY-highest>=2.0;
    }

    private static void submitGeometry(LevelRenderContext context, Geometry geometry, Vec3 center, int color, float opacity) {
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(center.x,center.y,center.z);
        int fill=Mth.clamp(Math.round(((color>>>24)&255)*opacity),0,255)<<24 | color&0xFFFFFF;
        if ((fill>>>24)!=0) context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugQuads(),
                (pose,out)-> { for (FaceBox f:geometry.faces) face(out,pose,f,fill); });
        context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.linesTranslucent(),
                (pose,out)-> { for (Edge e:geometry.edges) line(out,pose,e,color,2); });
        stack.popPose();
    }

    private static void submitBox(LevelRenderContext context, Vec3 min, Vec3 max, int color, float opacity, float width) {
        Geometry geometry=cubeBounds((float)min.x,(float)min.y,(float)min.z,(float)max.x,(float)max.y,(float)max.z);
        submitGeometry(context,geometry,Vec3.ZERO,color,opacity);
    }

    private static void submitRing(LevelRenderContext context, Vec3 center, float radius, float thickness, int color) {
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(center.x,center.y,center.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.debugQuads(),(pose,out)->{
            float inner=Math.max(0,radius-thickness*.5F), outer=radius+thickness*.5F;
            for(int i=0;i<96;i++) quad(out,pose,color,CIRCLE_X[i]*inner,0,CIRCLE_Z[i]*inner,
                    CIRCLE_X[i]*outer,0,CIRCLE_Z[i]*outer,CIRCLE_X[i+1]*outer,0,CIRCLE_Z[i+1]*outer,
                    CIRCLE_X[i+1]*inner,0,CIRCLE_Z[i+1]*inner);
        }); stack.popPose();
    }

    private static void submitDisc(LevelRenderContext context, Vec3 center, float radius, int centerColor, int rimColor) {
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(center.x,center.y-.002,center.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.debugTriangleFan(),(pose,out)->{
            out.addVertex(pose,0,0,0).setColor(centerColor);
            for(int i=0;i<=96;i++) out.addVertex(pose,CIRCLE_X[i]*radius,0,CIRCLE_Z[i]*radius).setColor(rimColor);
        }); stack.popPose();
    }

    private static Geometry cube(float size) { float h=size*.5F; return cubeBounds(-h,-h,-h,h,h,h); }
    private static Geometry cubeBounds(float x0,float y0,float z0,float x1,float y1,float z1) {
        List<FaceBox> faces=new ArrayList<>(6); Set<Edge> edges=new HashSet<>(12);
        for(Face f:Face.values()) addFace(faces,edges,x0,y0,z0,x1,y1,z1,f);
        return new Geometry(faces.toArray(FaceBox[]::new),edges.toArray(Edge[]::new));
    }

    private static Geometry explosiveShell() {
        boolean[][][] shape=new boolean[8][7][7];
        for(int y=0;y<8;y++)for(int z=0;z<7;z++)for(int x=0;x<7;x++){
            float dx=x-3,dy=y-3.5F,dz=z-3,d=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
            shape[y][z][x]=d<=3.5F&&d>=2.5F;
        }
        return voxelGeometry(shape,-3.5F,-4,-3.5F,false);
    }

    private static Geometry explosiveUnderground() {
        String[][] rows={{"1122222211","1122322111","14......21","2.......5.","5........2","2........2","2.......62","2.......21","22...5221.",".1222621.."},
                {"..222255..",".6257526..","68......2.","2.......52","5........2","2........2","2.......62","2.......2.","21...952..","..22222..."},
                {"..2555....",".665..555.","2.......52","5........6","2........6","2........2","6.......22","2.......22","2.....562.",".2222226.."},
                {".55.......","55........","5........5",".........5","5........5","5........6","........55","5.......55","5......55.","55555555.."}};
        boolean[][][] shape=new boolean[4][10][10];
        for(int y=0;y<4;y++)for(int z=0;z<10;z++)for(int x=0;x<10;x++)shape[y][z][x]=rows[y][z].charAt(x)!='.';
        return voxelGeometry(shape,-5,-2,-5,true);
    }

    private static Geometry voxelGeometry(boolean[][][] shape,float ox,float oy,float oz,boolean bottom) {
        List<FaceBox> faces=new ArrayList<>(); Set<Edge> edges=new HashSet<>();
        int ys=shape.length,zs=shape[0].length,xs=shape[0][0].length;
        for(int y=0;y<ys;y++)for(int z=0;z<zs;z++)for(int x=0;x<xs;x++)if(shape[y][z][x])for(Face f:Face.values()){
            int nx=x+f.dx,ny=y+f.dy,nz=z+f.dz;
            if(nx<0||nx>=xs||ny<0||ny>=ys||nz<0||nz>=zs||!shape[ny][nz][nx])
                addFace(faces,edges,ox+x,oy+y,oz+z,ox+x+1,oy+y+1,oz+z+1,f);
        }
        if(bottom)addFace(faces,edges,-5,-2.01F,-5,5,-2,5,Face.UP);
        return new Geometry(faces.toArray(FaceBox[]::new),edges.toArray(Edge[]::new));
    }

    private static void addFace(List<FaceBox> faces,Set<Edge> edges,float x0,float y0,float z0,float x1,float y1,float z1,Face f){
        FaceBox box=new FaceBox(x0,y0,z0,x1,y1,z1,f); faces.add(box);
        float[][] v=vertices(box); for(int i=0;i<4;i++)edges.add(Edge.of(v[i],v[(i+1)&3]));
    }
    private static float[][] vertices(FaceBox b){return switch(b.face){
        case DOWN->new float[][]{{b.x0,b.y0,b.z0},{b.x0,b.y0,b.z1},{b.x1,b.y0,b.z1},{b.x1,b.y0,b.z0}};
        case UP->new float[][]{{b.x0,b.y1,b.z0},{b.x1,b.y1,b.z0},{b.x1,b.y1,b.z1},{b.x0,b.y1,b.z1}};
        case NORTH->new float[][]{{b.x0,b.y0,b.z0},{b.x1,b.y0,b.z0},{b.x1,b.y1,b.z0},{b.x0,b.y1,b.z0}};
        case SOUTH->new float[][]{{b.x0,b.y0,b.z1},{b.x0,b.y1,b.z1},{b.x1,b.y1,b.z1},{b.x1,b.y0,b.z1}};
        case WEST->new float[][]{{b.x0,b.y0,b.z0},{b.x0,b.y1,b.z0},{b.x0,b.y1,b.z1},{b.x0,b.y0,b.z1}};
        case EAST->new float[][]{{b.x1,b.y0,b.z0},{b.x1,b.y0,b.z1},{b.x1,b.y1,b.z1},{b.x1,b.y1,b.z0}};};}
    private static void face(VertexConsumer out,PoseStack.Pose pose,FaceBox f,int color){float[][]v=vertices(f);quad(out,pose,color,v[0][0],v[0][1],v[0][2],v[1][0],v[1][1],v[1][2],v[2][0],v[2][1],v[2][2],v[3][0],v[3][1],v[3][2]);}
    private static void quad(VertexConsumer o,PoseStack.Pose p,int c,float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz){o.addVertex(p,ax,ay,az).setColor(c);o.addVertex(p,bx,by,bz).setColor(c);o.addVertex(p,cx,cy,cz).setColor(c);o.addVertex(p,dx,dy,dz).setColor(c);}
    private static void line(VertexConsumer o,PoseStack.Pose p,Edge e,int c,float width){o.addVertex(p,e.ax,e.ay,e.az).setColor(c).setNormal(p,e.nx,e.ny,e.nz).setLineWidth(width);o.addVertex(p,e.bx,e.by,e.bz).setColor(c).setNormal(p,e.nx,e.ny,e.nz).setLineWidth(width);}
    private static boolean named(String actual,String configured){return configured!=null&&!configured.isBlank()&&actual.contains(configured.replace("%%"," ").toLowerCase(Locale.ROOT));}
    private static boolean selected(String module,String setting,String option){return PhazeRuntime.multiContains(module,setting,option);}
    private static int color(String module,String theme,String preset){return WorldModuleRenderer.helperColor(module,theme,preset);}
    private enum Kind{NONE,TRAP,LAMP,STUN,EXPLOSIVE}
    private static final class SnowballTrail {
        final Snowball entity;
        final Deque<Vec3> points = new ArrayDeque<>();
        long tick = Long.MIN_VALUE;
        SnowballTrail(Snowball entity) { this.entity = entity; }
    }
    private enum Face{DOWN(0,-1,0),UP(0,1,0),NORTH(0,0,-1),SOUTH(0,0,1),WEST(-1,0,0),EAST(1,0,0);final int dx,dy,dz;Face(int x,int y,int z){dx=x;dy=y;dz=z;}}
    private record FaceBox(float x0,float y0,float z0,float x1,float y1,float z1,Face face){}
    private record Geometry(FaceBox[] faces,Edge[] edges){}
    private record Edge(float ax,float ay,float az,float bx,float by,float bz,float nx,float ny,float nz){static Edge of(float[]a,float[]b){if(compare(a,b)>0){float[]t=a;a=b;b=t;}float x=b[0]-a[0],y=b[1]-a[1],z=b[2]-a[2],l=(float)Math.sqrt(x*x+y*y+z*z);return new Edge(a[0],a[1],a[2],b[0],b[1],b[2],l==0?0:x/l,l==0?1:y/l,l==0?0:z/l);}static int compare(float[]a,float[]b){int c=Float.compare(a[0],b[0]);if(c==0)c=Float.compare(a[1],b[1]);if(c==0)c=Float.compare(a[2],b[2]);return c;}}

    record Hit(Vec3 position, HitResult.Type type, Direction face, Entity entity) { }
}
