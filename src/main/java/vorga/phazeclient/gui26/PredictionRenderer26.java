package vorga.phazeclient.gui26;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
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
import net.minecraft.world.entity.projectile.ThrowableProjectile;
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
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.component.ChargedProjectiles;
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
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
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
    private static Object cachedHeldWorld;
    private static long cachedHeldTick;
    private static List<Trajectory> cachedHeld = List.of();
    private static Object cachedLiveWorld;
    private static long cachedLiveNanos;
    private static long cachedLiveTick;
    private static List<Trajectory> cachedLive = List.of();

    private PredictionRenderer26() { }

    static void reset() {
        FRAME.clear();
        cachedHeldWorld = cachedLiveWorld = null;
        cachedHeld = cachedLive = List.of();
    }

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
            Vec3 anchor = trajectory.source == null ? null : trajectory.source.getPosition(
                    minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            submitLine(context, trajectory.points, camera, color, width,
                    trajectory.source != null && fade, fadeDistance, anchor);
            if (PhazeRuntime.bool("predictions", "Show Marker") && trajectory.hit.type != HitResult.Type.MISS)
                submitMarker(context, trajectory.hit, camera, color);
        }
    }

    private static List<Trajectory> held(LevelRenderContext context, Minecraft minecraft) {
        ItemStack stack = classify(minecraft.player.getMainHandItem()) != Type.NONE
                ? minecraft.player.getMainHandItem() : minecraft.player.getOffhandItem();
        Type type = classify(stack);
        if (type == Type.NONE) return List.of();
        if ((type == Type.BOW || type == Type.TRIDENT) && (!minecraft.player.isUsingItem()
                || !ItemStack.isSameItemSameComponents(stack, minecraft.player.getUseItem()))) return List.of();
        double speed = speed(type, stack, minecraft);
        if (speed <= 0) return List.of();
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = (minecraft.options.getCameraType().isFirstPerson()
                ? context.levelState().cameraRenderState.pos : minecraft.player.getEyePosition(partial)).add(0,-.1F,0);
        float pitch=minecraft.player.getXRot(), yaw=minecraft.player.getYRot();
        float roll=type == Type.EXPERIENCE || type == Type.POTION ? -20 : 0;
        double yawRad=Math.toRadians(yaw),pitchRad=Math.toRadians(pitch);
        Vec3 look=new Vec3(-Math.sin(yawRad)*Math.cos(pitchRad),-Math.sin(Math.toRadians(pitch+roll)),
                Math.cos(yawRad)*Math.cos(pitchRad)).normalize();
        Vec3 movement=minecraft.player.getDeltaMovement();
        Vec3 motion=look.scale(speed);
        if (type != Type.CROSSBOW) motion=motion.add(movement.x,minecraft.player.onGround()?0:movement.y,movement.z);
        int count=type == Type.CROSSBOW ? Math.clamp(stack.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY).items().size(),1,16) : 1;
        boolean multishot=type == Type.CROSSBOW && hasMultishot(stack);
        long key=31*hash(eye,motion,speed,type.ordinal(),multishot)+count;
        long tick=minecraft.level.getGameTime();
        if (cachedHeldWorld == minecraft.level && cachedHeldTick == tick && cachedHeldKey == key) return cachedHeld;
        ArrayList<Trajectory> result=new ArrayList<>(count);
        Vec3 up=Vec3.directionFromRotation(pitch-90,yaw);
        for (int i=0;i<count;i++) {
            float step=count == 1 ? 0 : (multishot ? 20F : 0)/(count-1);
            float angle=(count-1)%2*step/2+(i%2 == 0 ? 1 : -1)*((i+1)/2)*step;
            Vec3 shot=type == Type.CROSSBOW ? rotateAround(look,up,angle).scale(speed) : motion;
            TrajectoryHit hit=simulateFull(minecraft,eye,shot,type.gravity,minecraft.player,type);
            if (hit != null) result.add(new Trajectory(hit.path,hit,null));
        }
        cachedHeldWorld=minecraft.level;cachedHeldTick=tick;cachedHeldKey=key;cachedHeld=List.copyOf(result);
        return cachedHeld;
    }

    private static void collectLive(Minecraft minecraft, List<Trajectory> out) {
        long tick=minecraft.level.getGameTime();
        if(cachedLiveWorld==minecraft.level&&cachedLiveTick==tick){out.addAll(cachedLive);return;}
        ArrayList<Trajectory> built=new ArrayList<>(4);
        float partial=minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Entity e : minecraft.level.entitiesForRendering()) {
            if (!(e instanceof Projectile projectile) || projectile.getOwner()!=minecraft.player
                    || !projectile.isAlive() || projectile.getDeltaMovement().lengthSqr()<1.0E-4) continue;
            Type type=liveType(e);
            if (type == Type.NONE || (e instanceof AbstractArrow arrow && arrow.isNoPhysics())) continue;
            double gravity=e.isNoGravity()?0:type.gravity;
            TrajectoryHit hit=simulateFull(minecraft,e.position(),e.getDeltaMovement(),gravity,e,type);
            if(hit!=null)built.add(new Trajectory(hit.path,hit,e));
        }
        cachedLiveWorld=minecraft.level;cachedLiveTick=tick;cachedLive=List.copyOf(built);out.addAll(cachedLive);
    }

    static AbilityHelperRenderer.Hit simulate(Minecraft minecraft, Vec3 start, Vec3 velocity,
                                               double gravity, Entity owner) {
        TrajectoryHit full=simulateFull(minecraft,start,velocity,gravity,owner,Type.THROWABLE);
        return full==null?null:new AbilityHelperRenderer.Hit(full.position,full.type,full.face,full.entity);
    }

    private static TrajectoryHit simulateFull(Minecraft minecraft,Vec3 start,Vec3 velocity,double gravity,Entity owner,Type type){
        ArrayList<Vec3> path=new ArrayList<>(80); path.add(start);
        Vec3 pos=start,motion=velocity;
        boolean persistent=type == Type.BOW || type == Type.CROSSBOW || type == Type.TRIDENT;
        for(int i=0;i<MAX_STEPS;i++){
            boolean water=minecraft.level.getFluidState(net.minecraft.core.BlockPos.containing(pos)).is(FluidTags.WATER);
            double drag=water?(type == Type.TRIDENT?.99:persistent?.6:.8):.99F;
            Vec3 movement=motion;
            motion=persistent?motion.scale(drag):motion.add(0,-gravity,0).scale(drag);
            if (!persistent) movement=motion;
            Vec3 next=pos.add(movement);
            HitResult block=minecraft.level.clipIncludingBorder(new ClipContext(pos,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
            Vec3 clipped=block.getType()==HitResult.Type.MISS?next:block.getLocation();
            EntityHitResult entity=ProjectileUtil.getEntityHitResult(minecraft.level,owner,pos,clipped,new AABB(pos,next).inflate(1),
                    candidate->candidate!=minecraft.player&&candidate!=owner&&candidate.isAlive()
                            &&!candidate.isSpectator()&&candidate.canBeHitByProjectile(),.3F);
            if(entity!=null && (block.getType()==HitResult.Type.MISS
                    || pos.distanceToSqr(entity.getLocation())<pos.distanceToSqr(block.getLocation()))){
                path.add(entity.getLocation()); return new TrajectoryHit(entity.getLocation(),HitResult.Type.ENTITY,Direction.UP,entity.getEntity(),path);
            }
            if(block.getType()!=HitResult.Type.MISS){
                path.add(block.getLocation()); Direction face=block instanceof BlockHitResult b?b.getDirection():Direction.UP;
                return new TrajectoryHit(block.getLocation(),HitResult.Type.BLOCK,face,null,path);
            }
            path.add(next);
            if (persistent) motion=motion.add(0,-gravity,0);
            pos=next;
            if(pos.y<minecraft.level.getMinY()-64)break;
        }
        return new TrajectoryHit(pos,HitResult.Type.MISS,Direction.UP,null,path);
    }

    private static void submitLine(LevelRenderContext context,List<Vec3> points,Vec3 camera,int color,float width,boolean fade,float fadeDistance,Vec3 anchor){
        if(points.size()<2)return;
        PoseStack stack=context.poseStack(); stack.pushPose(); stack.translate(-camera.x,-camera.y,-camera.z);
        context.submitNodeCollector().submitCustomGeometry(stack,RenderTypes.linesTranslucent(),(pose,out)->{
            float walked=0;
            for(int i=1;i<points.size();i++){
                Vec3 a=i==1&&anchor!=null?anchor:points.get(i-1),b=points.get(i); float segment=(float)a.distanceTo(b);
                if (segment < 1.0E-6F) continue;
                int alphaA=fade?Mth.clamp(Math.round(255*Math.min(1,walked/fadeDistance)),0,255):255;
                int alphaB=fade?Mth.clamp(Math.round(255*Math.min(1,(walked+segment)/fadeDistance)),0,255):255;
                Vec3 normal=b.subtract(a).scale(1/segment);
                vertexLine(out,pose,a,color&0xFFFFFF|alphaA<<24,width,normal); vertexLine(out,pose,b,color&0xFFFFFF|alphaB<<24,width,normal); walked+=segment;
            }
        }); stack.popPose();
    }

    private static void submitMarker(LevelRenderContext context,TrajectoryHit hit,Vec3 camera,int color){
        float radius=(float)Math.max(.1,PhazeRuntime.number("predictions","Marker Size"));
        Vec3 center=hit.position.subtract(camera);
        boolean sphere=!PhazeRuntime.text("predictions","Marker Style").equalsIgnoreCase("Circle");
        if(sphere&&hit.type!=HitResult.Type.ENTITY)center=center.add(0,PhazeRuntime.number("predictions","Sphere Y Offset"),0);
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
    private static void vertexLine(VertexConsumer o,PoseStack.Pose p,Vec3 v,int c,float w,Vec3 n){o.addVertex(p,(float)v.x,(float)v.y,(float)v.z).setColor(c).setNormal(p,(float)n.x,(float)n.y,(float)n.z).setLineWidth(w);}
    private static void q(VertexConsumer o,PoseStack.Pose p,int c,float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz){o.addVertex(p,ax,ay,az).setColor(c);o.addVertex(p,bx,by,bz).setColor(c);o.addVertex(p,cx,cy,cz).setColor(c);o.addVertex(p,dx,dy,dz).setColor(c);}

    private static Type classify(ItemStack s){if(s==null||s.isEmpty())return Type.NONE;if(s.is(Items.SNOWBALL)||s.is(Items.EGG)||s.is(Items.ENDER_PEARL))return Type.THROWABLE;if(s.is(Items.EXPERIENCE_BOTTLE))return Type.EXPERIENCE;if(s.is(Items.SPLASH_POTION)||s.is(Items.LINGERING_POTION))return Type.POTION;if(s.is(Items.TRIDENT))return Type.TRIDENT;if(s.is(Items.BOW))return Type.BOW;if(s.is(Items.CROSSBOW))return Type.CROSSBOW;return Type.NONE;}
    private static double speed(Type t,ItemStack stack,Minecraft m){return switch(t){case THROWABLE->1.5;case EXPERIENCE->(double).7F;case POTION->.5;case TRIDENT->m.player.getTicksUsingItem()>=10&&EnchantmentHelper.getTridentSpinAttackStrength(stack,m.player)<=0?2.5:0;case CROSSBOW->CrossbowItem.isCharged(stack)&&!stack.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY).contains(Items.FIREWORK_ROCKET)?(double)3.15F:0;case BOW->{int ticks=m.player.getTicksUsingItem();float f=ticks/20F;f=Math.min(1,(f*f+f*2)/3);yield f<.1?0:f*3;}default->0;};}
    private static boolean hasMultishot(ItemStack stack){var ench=stack.getOrDefault(DataComponents.ENCHANTMENTS,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);for(var holder:ench.keySet())if(holder.unwrapKey().filter(k->k.equals(Enchantments.MULTISHOT)).isPresent()&&ench.getLevel(holder)>0)return true;return false;}
    private static Vec3 rotateAround(Vec3 v,Vec3 axis,float deg){double r=Math.toRadians(deg),c=Math.cos(r),s=Math.sin(r);return v.scale(c).add(axis.cross(v).scale(s)).add(axis.scale(axis.dot(v)*(1-c))).normalize();}
    private static Type liveType(Entity e){if(e instanceof ThrownTrident)return Type.TRIDENT;if(e instanceof AbstractArrow)return Type.BOW;if(e instanceof ThrownExperienceBottle)return Type.EXPERIENCE;if(e instanceof AbstractThrownPotion)return Type.POTION;if(e instanceof ThrowableProjectile)return Type.THROWABLE;return Type.NONE;}
    private static int entityColor(){if(!PhazeRuntime.bool("predictions","Entity Hit Color"))return WorldModuleRenderer.helperColor("predictions","Theme Color","Color Preset");if(PhazeRuntime.bool("predictions","Entity Theme Color"))return PhazeRuntime.themeAccent();String p=PhazeRuntime.text("predictions","Entity Color Preset");if(p.equalsIgnoreCase("Default"))return 0xFFFE5053;return WorldModuleRenderer.helperColor("predictions","Entity Theme Color","Entity Color Preset");}
    private static long hash(Vec3 a,Vec3 b,double speed,int type,boolean multi){long h=Double.doubleToLongBits(a.x);h=31*h+Double.doubleToLongBits(a.y);h=31*h+Double.doubleToLongBits(a.z);h=31*h+Double.doubleToLongBits(b.x);h=31*h+Double.doubleToLongBits(b.y);h=31*h+Double.doubleToLongBits(b.z);h=31*h+Double.doubleToLongBits(speed);return 31*h+type+(multi?1:0);}
    private enum Type{NONE(0),THROWABLE(.03),EXPERIENCE(.07),POTION(.05),TRIDENT(.05),BOW(.05),CROSSBOW(.05);final double gravity;Type(double gravity){this.gravity=gravity;}}
    private record Trajectory(List<Vec3> points,TrajectoryHit hit,Entity source){}
    private static final class TrajectoryHit{final Vec3 position;final HitResult.Type type;final Direction face;final Entity entity;final List<Vec3> path;TrajectoryHit(Vec3 p,HitResult.Type t,Direction f,Entity e,List<Vec3> path){position=p;type=t;face=f;entity=e;this.path=path;}}
}
