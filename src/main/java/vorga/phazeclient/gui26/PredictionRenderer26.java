package vorga.phazeclient.gui26;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Backend-neutral port of the 1.21.4 Predictions renderer. */
final class PredictionRenderer26 {
    private static final Identifier GLOW_TEXTURE = Identifier.fromNamespaceAndPath(
            "phaze", "textures/particles/bloom/bloom_soft.png");
    private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withLocation(Identifier.fromNamespaceAndPath("phaze", "pipeline/prediction_glow"))
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(false)
                    .build());
    private static final RenderType GLOW = RenderType.create("phaze_prediction_glow",
            RenderSetup.builder(GLOW_PIPELINE)
                    .withTexture("Sampler0", GLOW_TEXTURE)
                    .sortOnUpload()
                    .createRenderSetup());
    private static final int MAX_STEPS = 240;
    private static final float[] YAW_OFFSETS = {-10, 0, 10};
    private static final ArrayList<Trajectory> FRAME = new ArrayList<>(8);
    private static long cachedHeldNanos;
    private static long cachedHeldKey;
    private static List<Trajectory> cachedHeld = List.of();
    private static Object cachedLiveWorld;
    private static long cachedLiveNanos;
    private static List<Trajectory> cachedLive = List.of();

    private PredictionRenderer26() { }

    static void submit(LevelRenderContext context, Minecraft minecraft) {
        FRAME.clear();
        if (PhazeRuntime.bool("predictions", "Predict Held")) FRAME.addAll(held(context, minecraft));
        collectLive(minecraft, FRAME);
        if (FRAME.isEmpty()) return;

        Vec3 camera = context.levelState().cameraRenderState.pos;
        float width = (float)Math.max(1, PhazeRuntime.number("predictions", "Line Width"));
        boolean fade = PhazeRuntime.bool("predictions", "Smooth Fade");
        float fadeDistance = (float)Math.max(.1, PhazeRuntime.number("predictions", "Fade Distance"));
        int normal = WorldModuleRenderer.helperColor("predictions", "Theme Color", "Color Preset");
        int entity = entityColor();
        for (Trajectory trajectory : FRAME) {
            int color = trajectory.hit.type == HitResult.Type.ENTITY ? entity : normal;
            submitLine(context, trajectory.points, camera, color, width,
                    fade && trajectory.live, fadeDistance);
            if (PhazeRuntime.bool("predictions", "Show Marker") && trajectory.hit.type != HitResult.Type.MISS)
                submitMarker(context, trajectory.hit, camera, color);
        }
    }

    private static List<Trajectory> held(LevelRenderContext context, Minecraft minecraft) {
        ItemStack stack = classify(minecraft.player.getMainHandItem()) != Type.NONE
                ? minecraft.player.getMainHandItem() : minecraft.player.getOffhandItem();
        Type type = classify(stack);
        if (type == Type.NONE) return List.of();
        if (type == Type.BOW && !minecraft.player.isUsingItem()) return List.of();
        double speed = speed(type, stack, minecraft);
        if (speed <= 0) return List.of();
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = minecraft.player.getEyePosition(partial);
        var camera = context.levelState().cameraRenderState;
        Vec3 look = Vec3.directionFromRotation(camera.xRot, camera.yRot);
        boolean multishot = type == Type.CROSSBOW && hasMultishot(stack);
        long key = hash(Vec3.ZERO, Vec3.ZERO, speed, type.ordinal(), multishot);
        long now = System.nanoTime();
        // 120 Hz prediction refresh: much smoother than the 20 Hz world tick,
        // while avoiding a full 240-step collision simulation at uncapped FPS.
        if (cachedHeldKey == key && now - cachedHeldNanos < 8_333_333L) return cachedHeld;

        double gravity = type == Type.EXPERIENCE ? .03 : type == Type.POTION ? .03
                : (type == Type.BOW || type == Type.CROSSBOW || type == Type.TRIDENT) ? .05 : .03;
        ArrayList<Trajectory> result = new ArrayList<>(multishot ? 3 : 1);
        if (multishot) {
            for (float yaw : YAW_OFFSETS) {
                Vec3 shot = rotateYaw(look, yaw).scale(speed);
                TrajectoryHit hit = simulateFull(minecraft, eye, shot, gravity, minecraft.player);
                if (hit != null) {
                    hit = snapToTarget(minecraft, eye, rotateYaw(look, yaw), hit);
                    result.add(new Trajectory(hit.path, hit, false));
                }
            }
        } else {
            TrajectoryHit hit = simulateFull(minecraft, eye, look.scale(speed), gravity, minecraft.player);
            if (hit != null) {
                hit = snapToTarget(minecraft, eye, look, hit);
                result.add(new Trajectory(hit.path, hit, false));
            }
        }
        cachedHeldNanos=now; cachedHeldKey=key; cachedHeld=List.copyOf(result);
        return cachedHeld;
    }

    private static void collectLive(Minecraft minecraft, List<Trajectory> out) {
        long now=System.nanoTime();
        if(cachedLiveWorld==minecraft.level&&now-cachedLiveNanos<8_333_333L){out.addAll(cachedLive);return;}
        ArrayList<Trajectory> built=new ArrayList<>(4);
        float partial=minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Entity e : minecraft.level.entitiesForRendering()) {
            if (!(e instanceof Projectile projectile) || projectile.getOwner()!=minecraft.player
                    || !projectile.isAlive() || projectile.getDeltaMovement().lengthSqr()<1.0E-4) continue;
            String simple=e.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            if (simple.contains("firework") || simple.contains("windcharge")) continue;
            double gravity = e instanceof AbstractArrow ? .05 : .03;
            Vec3 start=e.getPosition(partial);
            TrajectoryHit hit=simulateFull(minecraft,start,e.getDeltaMovement(),gravity,e);
            if(hit!=null)built.add(new Trajectory(hit.path,hit,true));
        }
        cachedLiveWorld=minecraft.level;cachedLiveNanos=now;cachedLive=List.copyOf(built);out.addAll(cachedLive);
    }

    private static TrajectoryHit snapToTarget(Minecraft minecraft,Vec3 eye,Vec3 look,TrajectoryHit ballistic){
        double range=Math.max(8,eye.distanceTo(ballistic.position)*1.5);
        Vec3 end=eye.add(look.scale(range));
        EntityHitResult entity=ProjectileUtil.getEntityHitResult(minecraft.player,eye,end,
                minecraft.player.getBoundingBox().expandTowards(look.scale(range)).inflate(1),
                candidate->candidate instanceof LivingEntity&&candidate!=minecraft.player&&candidate.isAlive()
                        &&!candidate.isSpectator()&&(!candidate.isInvisible()||candidate.isCurrentlyGlowing()),range*range);
        if(entity==null)return ballistic;
        HitResult block=minecraft.level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,minecraft.player));
        if(block.getType()==HitResult.Type.BLOCK&&eye.distanceToSqr(block.getLocation())<eye.distanceToSqr(entity.getLocation()))return ballistic;
        List<Vec3> path=List.of(eye,entity.getLocation());
        return new TrajectoryHit(entity.getLocation(),HitResult.Type.ENTITY,Direction.UP,entity.getEntity(),path);
    }

    static AbilityHelperRenderer.Hit simulate(Minecraft minecraft, Vec3 start, Vec3 velocity,
                                               double gravity, Entity owner) {
        TrajectoryHit full=simulateFull(minecraft,start,velocity,gravity,owner);
        return full==null?null:new AbilityHelperRenderer.Hit(full.position,full.type,full.face,full.entity);
    }

    private static TrajectoryHit simulateFull(Minecraft minecraft,Vec3 start,Vec3 velocity,double gravity,Entity owner){
        ArrayList<Vec3> path=new ArrayList<>(80); path.add(start);
        Vec3 pos=start,motion=velocity;
        for(int i=0;i<MAX_STEPS;i++){
            Vec3 next=pos.add(motion);
            HitResult block=minecraft.level.clip(new ClipContext(pos,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
            EntityHitResult entity=ProjectileUtil.getEntityHitResult(owner,pos,next,new AABB(pos,next).inflate(1),
                    candidate->candidate instanceof LivingEntity&&candidate!=minecraft.player&&candidate!=owner
                            && candidate.isAlive()&&!candidate.isSpectator()
                            &&(!candidate.isInvisible()||candidate.isCurrentlyGlowing()),pos.distanceToSqr(next)+1.0E-7);
            if(entity!=null && (block.getType()==HitResult.Type.MISS
                    || pos.distanceToSqr(entity.getLocation())<pos.distanceToSqr(block.getLocation()))){
                path.add(entity.getLocation()); return new TrajectoryHit(entity.getLocation(),HitResult.Type.ENTITY,Direction.UP,entity.getEntity(),path);
            }
            if(block.getType()!=HitResult.Type.MISS){
                path.add(block.getLocation()); Direction face=block instanceof BlockHitResult b?b.getDirection():Direction.UP;
                return new TrajectoryHit(block.getLocation(),HitResult.Type.BLOCK,face,null,path);
            }
            path.add(next);
            boolean water=minecraft.level.getFluidState(net.minecraft.core.BlockPos.containing(pos)).is(FluidTags.WATER);
            motion=motion.scale(water?.8:.99).add(0,-gravity,0); pos=next;
            if(pos.y<minecraft.level.getMinY()-64)break;
        }
        return new TrajectoryHit(pos,HitResult.Type.MISS,Direction.UP,null,path);
    }

    private static void submitLine(LevelRenderContext context,List<Vec3> points,Vec3 camera,int color,float width,boolean fade,float fadeDistance){
        if(points.size()<2)return;
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(-camera.x,-camera.y,-camera.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.linesTranslucent(),(pose,out)->{
            float walked=0;
            for(int i=1;i<points.size();i++){
                Vec3 a=points.get(i-1),b=points.get(i); float segment=(float)a.distanceTo(b);
                int alphaA=fade?Mth.clamp(Math.round(255*Math.min(1,walked/fadeDistance)),0,255):255;
                int alphaB=fade?Mth.clamp(Math.round(255*Math.min(1,(walked+segment)/fadeDistance)),0,255):255;
                vertexLine(out,pose,a,color&0xFFFFFF|alphaA<<24,width); vertexLine(out,pose,b,color&0xFFFFFF|alphaB<<24,width); walked+=segment;
            }
        }); stack.popPose();
    }

    private static void submitMarker(LevelRenderContext context,TrajectoryHit hit,Vec3 camera,int color){
        float radius=(float)Math.max(.1,PhazeRuntime.number("predictions","Marker Size"));
        Vec3 center=hit.position.subtract(camera);
        boolean sphere=!PhazeRuntime.text("predictions","Marker Style").equalsIgnoreCase("Circle");
        if(sphere)center=center.add(0,PhazeRuntime.number("predictions","Sphere Y Offset"),0);
        float pulse=1;
        if(PhazeRuntime.bool("predictions","Glow Pulsate")){
            double speed=PhazeRuntime.number("predictions","Pulsate Speed");
            pulse=.1F+.9F*(float)(.5+.5*Math.sin(System.nanoTime()*1.0E-9*speed*Math.PI*2));
        }
        if(PhazeRuntime.bool("predictions","Glow")){
            float strength=(float)Math.max(.2,PhazeRuntime.number("predictions","Glow Strength"));
            float glowRadius=radius*(1.6F+strength*1.4F);
            int alpha=Mth.clamp(Math.round(110.0F*Math.min(2.0F,strength)*pulse),0,255);
            submitGlow(context,center,glowRadius,alpha<<24|color&0xFFFFFF);
        }
        if(sphere){
            int alpha=Mth.clamp((int)Math.round(PhazeRuntime.number("predictions","Sphere Opacity")*2.55),0,255);
            submitSphere(context,center,radius,alpha<<24|color&0xFFFFFF,12,18);
        }else{
            float thickness=(float)Math.max(.02,PhazeRuntime.number("predictions","Circle Thickness"));
            submitOrientedRing(context,center.add(hit.face.getStepX()*.02,hit.face.getStepY()*.02,hit.face.getStepZ()*.02),
                    radius*1.35F,thickness,color,hit.face);
        }
    }

    private static void submitGlow(LevelRenderContext context,Vec3 center,float radius,int color){
        PoseStack stack=context.poseStack();stack.pushPose();
        stack.translate(center.x,center.y,center.z);
        stack.mulPose(context.levelState().cameraRenderState.orientation);
        context.submitNodeCollector().submitCustomGeometry(stack,GLOW,(pose,out)->{
            out.addVertex(pose,-radius,-radius,0).setUv(0,1).setColor(color);
            out.addVertex(pose, radius,-radius,0).setUv(1,1).setColor(color);
            out.addVertex(pose, radius, radius,0).setUv(1,0).setColor(color);
            out.addVertex(pose,-radius, radius,0).setUv(0,0).setColor(color);
        });
        stack.popPose();
    }

    private static void submitSphere(LevelRenderContext context,Vec3 center,float radius,int color,int lat,int lon){
        PoseStack stack=context.poseStack();stack.pushPose();stack.translate(center.x,center.y,center.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.debugQuads(),(pose,out)->{
            for(int y=0;y<lat;y++){
                double a0=-Math.PI/2+Math.PI*y/lat,a1=-Math.PI/2+Math.PI*(y+1)/lat;
                float y0=(float)Math.sin(a0)*radius,y1=(float)Math.sin(a1)*radius,r0=(float)Math.cos(a0)*radius,r1=(float)Math.cos(a1)*radius;
                for(int x=0;x<lon;x++){
                    double b0=Math.PI*2*x/lon,b1=Math.PI*2*(x+1)/lon;
                    q(out,pose,color,(float)Math.cos(b0)*r0,y0,(float)Math.sin(b0)*r0,(float)Math.cos(b1)*r0,y0,(float)Math.sin(b1)*r0,
                            (float)Math.cos(b1)*r1,y1,(float)Math.sin(b1)*r1,(float)Math.cos(b0)*r1,y1,(float)Math.sin(b0)*r1);
                }
            }
        });stack.popPose();
    }

    private static void submitOrientedRing(LevelRenderContext context,Vec3 center,float radius,float width,int color,Direction face){
        PoseStack stack=context.poseStack();stack.pushPose();stack.translate(center.x,center.y,center.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.debugQuads(),(pose,out)->{
            float inner=radius-width*.5F,outer=radius+width*.5F;
            for(int i=0;i<64;i++){
                double a=Math.PI*2*i/64,b=Math.PI*2*(i+1)/64;
                Vec3 ai=ringPoint(face,a,inner),ao=ringPoint(face,a,outer),bo=ringPoint(face,b,outer),bi=ringPoint(face,b,inner);
                q(out,pose,color,(float)ai.x,(float)ai.y,(float)ai.z,(float)ao.x,(float)ao.y,(float)ao.z,(float)bo.x,(float)bo.y,(float)bo.z,(float)bi.x,(float)bi.y,(float)bi.z);
            }
        });stack.popPose();
    }

    private static Vec3 ringPoint(Direction face,double angle,float radius){
        double a=Math.cos(angle)*radius,b=Math.sin(angle)*radius;
        return switch(face.getAxis()){case Y->new Vec3(a,0,b);case X->new Vec3(0,a,b);case Z->new Vec3(a,b,0);};
    }
    private static void vertexLine(VertexConsumer o,PoseStack.Pose p,Vec3 v,int c,float w){o.addVertex(p,(float)v.x,(float)v.y,(float)v.z).setColor(c).setNormal(p,0,1,0).setLineWidth(w);}
    private static void q(VertexConsumer o,PoseStack.Pose p,int c,float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz){o.addVertex(p,ax,ay,az).setColor(c);o.addVertex(p,bx,by,bz).setColor(c);o.addVertex(p,cx,cy,cz).setColor(c);o.addVertex(p,dx,dy,dz).setColor(c);}

    private static Type classify(ItemStack s){if(s==null||s.isEmpty())return Type.NONE;if(s.is(Items.SNOWBALL)||s.is(Items.EGG)||s.is(Items.ENDER_PEARL))return Type.THROWABLE;if(s.is(Items.EXPERIENCE_BOTTLE))return Type.EXPERIENCE;if(s.is(Items.SPLASH_POTION)||s.is(Items.LINGERING_POTION))return Type.POTION;if(s.is(Items.TRIDENT))return Type.TRIDENT;if(s.is(Items.BOW))return Type.BOW;if(s.is(Items.CROSSBOW))return Type.CROSSBOW;return Type.NONE;}
    private static double speed(Type t,ItemStack stack,Minecraft m){return switch(t){case THROWABLE->1.5;case EXPERIENCE->.7;case POTION->.5;case TRIDENT->2.5;case CROSSBOW->CrossbowItem.isCharged(stack)?3.15:0;case BOW->{int ticks=m.player.getTicksUsingItem();float f=ticks/20F;f=(f*f+f*2)/3;yield Math.min(1,f)*3;}default->0;};}
    private static boolean hasMultishot(ItemStack stack){var ench=stack.getOrDefault(DataComponents.ENCHANTMENTS,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);for(var holder:ench.keySet())if(holder.unwrapKey().filter(k->k.equals(Enchantments.MULTISHOT)).isPresent()&&ench.getLevel(holder)>0)return true;return false;}
    private static Vec3 rotateYaw(Vec3 v,float deg){double r=Math.toRadians(deg),c=Math.cos(r),s=Math.sin(r);return new Vec3(v.x*c+v.z*s,v.y,-v.x*s+v.z*c).normalize();}
    private static int entityColor(){if(!PhazeRuntime.bool("predictions","Entity Hit Color"))return WorldModuleRenderer.helperColor("predictions","Theme Color","Color Preset");if(PhazeRuntime.bool("predictions","Entity Theme Color"))return PhazeRuntime.themeAccent();String p=PhazeRuntime.text("predictions","Entity Color Preset");if(p.equalsIgnoreCase("Default"))return 0xFFFE5053;return WorldModuleRenderer.helperColor("predictions","Entity Theme Color","Entity Color Preset");}
    private static long hash(Vec3 a,Vec3 b,double speed,int type,boolean multi){long h=Double.doubleToLongBits(a.x);h=31*h+Double.doubleToLongBits(a.y);h=31*h+Double.doubleToLongBits(a.z);h=31*h+Double.doubleToLongBits(b.x);h=31*h+Double.doubleToLongBits(b.y);h=31*h+Double.doubleToLongBits(b.z);h=31*h+Double.doubleToLongBits(speed);return 31*h+type+(multi?1:0);}
    private enum Type{NONE,THROWABLE,EXPERIENCE,POTION,TRIDENT,BOW,CROSSBOW}
    private record Trajectory(List<Vec3> points,TrajectoryHit hit,boolean live){}
    private static final class TrajectoryHit{final Vec3 position;final HitResult.Type type;final Direction face;final Entity entity;final List<Vec3> path;TrajectoryHit(Vec3 p,HitResult.Type t,Direction f,Entity e,List<Vec3> path){position=p;type=t;face=f;entity=e;this.path=path;}}
}
