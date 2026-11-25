package vorga.phazeclient.gui26.hud;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.ArrayList;
import java.util.List;

/** Extracts the camera entity and its vehicle into one depth-tested UI render. */
public final class PaperDollRenderer extends PictureInPictureRenderer<PaperDollRenderer.State> {
    private static long visibleUntil;
    private static Object visibleWorld;

    public PaperDollRenderer() { }

    static boolean visible(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("paper_doll")) return false;
        if (minecraft.gui.screen() instanceof ChatScreen) return true;
        if (PhazeRuntime.bool("paper_doll", "Hide During F3") && minecraft.getDebugOverlay().showDebugScreen()) return false;
        if (PhazeRuntime.bool("paper_doll", "Hide During Screens") && minecraft.gui.screen() != null) return false;
        if (PhazeRuntime.bool("paper_doll", "Hide In F5") && !minecraft.options.getCameraType().isFirstPerson()) return false;
        Entity subject = subject(minecraft);
        if (visibleWorld != minecraft.level) {
            visibleWorld = minecraft.level;
            visibleUntil = 0;
        }
        if (PhazeRuntime.bool("paper_doll", "Auto Hide") && subject instanceof LivingEntity living) {
            long now = System.nanoTime();
            if (living.isCrouching() || living.isSprinting() || living.isFallFlying() || living.isVisuallySwimming()
                    || living.isPassenger() || living.isBlocking() || living.isUsingItem() || living.swinging
                    || living.hurtTime > 0 || living.isOnFire() || living.isInPowderSnow) visibleUntil = now + 500_000_000L;
            else if (now > visibleUntil) return false;
        }
        return subject != null;
    }

    static void extract(GuiGraphicsExtractor graphics, Minecraft minecraft,
                        float x, float y, float width, float height, float hudScale) {
        Entity subject = subject(minecraft);
        if (subject == null) return;
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Entity root = subject.getRootVehicle();
        List<Entity> entities = new ArrayList<>(8);
        if (root != subject) {
            entities.add(root);
            for (Entity passenger : root.getPassengers()) {
                if (passenger != subject && entities.size() < 7) entities.add(passenger);
            }
        }
        entities.add(subject);
        float turn = (float)Math.atan(-PhazeRuntime.number("paper_doll", "Looking Sides") / 40.0);
        float tilt = (float)Math.atan(PhazeRuntime.number("paper_doll", "Looking Up/Down") / 40.0);
        float yaw = 180 + turn * 40;
        float bodyYaw = 180 + turn * 20;
        float fixedPitch = -tilt * 20;
        float realFacing = root instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot)
                : root.getYRot(partial);
        double angle = Math.toRadians((root instanceof LivingEntity ? bodyYaw : yaw) - realFacing);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        Vec3 rootPos = root.getPosition(partial);
        double subjectY = subject.getPosition(partial).y;
        float lift = 0;
        if (subject instanceof LivingEntity living && (living.isFallFlying() || living.isAutoSpinAttack())) {
            float ticks = living.getFallFlyingTicks() + partial;
            float progress = Mth.clamp(ticks * ticks / 100, 0, 1);
            lift = .8F + progress / 90;
        }
        List<Entry> entries = new ArrayList<>(entities.size());
        for (Entity entity : entities) {
            EntityRenderState state = minecraft.getEntityRenderDispatcher().extractEntity(entity, partial);
            state.nameTag = null;
            state.scoreText = null;
            state.shadowRadius = 0;
            state.shadowPieces.clear();
            state.lightCoords = 0xF000F0;
            if (state instanceof LivingEntityRenderState livingState) {
                String head = PhazeRuntime.text("paper_doll", "Doll Head Locked");
                float realBody = livingState.bodyRot;
                float realHead = realBody + livingState.yRot;
                boolean locked = head.equals("Locked");
                boolean followsBody = head.equals("Floaty") || head.equals("Floaty Horizontal");
                boolean pitchLocked = locked || head.equals("Floaty Horizontal") || head.equals("Static Horizontal");
                LivingEntity living = (LivingEntity)entity;
                pitchLocked |= living.isFallFlying() && PhazeRuntime.bool("paper_doll", "Lock Elytra Rotation")
                        || living.isAutoSpinAttack() && PhazeRuntime.bool("paper_doll", "Lock Spinning Rotation");
                float headYaw = locked ? yaw : yaw + realHead - (followsBody ? realBody : entity.getYRot(partial));
                livingState.bodyRot = bodyYaw;
                livingState.yRot = Mth.wrapDegrees(headYaw - bodyYaw);
                if (pitchLocked) livingState.xRot = fixedPitch;
                if (state instanceof AvatarRenderState avatar) {
                    avatar.shouldApplyFlyingYRot = false;
                    avatar.flyingYRot = 0;
                    // The source clears the player's last velocity for a stable cape.
                    avatar.capeLean = avatar.capeLean2 = 0;
                }
            } else if (state instanceof BoatRenderState boat) boat.yRot = yaw;
            else if (state instanceof MinecartRenderState cart) cart.yRot = yaw;
            Vec3 pos = entity.getPosition(partial);
            double dx = pos.x - rootPos.x, dz = pos.z - rootPos.z;
            entries.add(new Entry(state, dx * cos - dz * sin, pos.y - subjectY, dx * sin + dz * cos));
        }
        int x0 = Math.round(x), y0 = Math.round(y), x1 = Math.round(x + width), y1 = Math.round(y + height);
        if (x1 <= x0 || y1 <= y0) return;
        Quaternionf camera = new Quaternionf().rotationX((float)Math.toRadians(-tilt * 20));
        Quaternionf rotation = new Quaternionf().rotationZ((float)Math.PI).mul(camera);
        graphics.guiRenderState.addPicturesInPictureState(new State(List.copyOf(entries), rotation,
                new Quaternionf(camera).conjugate().rotateY((float)Math.PI), lift,
                x0, y0, x1, y1, 25 * hudScale, null,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
    }

    private static Entity subject(Minecraft minecraft) {
        Entity camera = minecraft.getCameraEntity();
        return camera == null ? minecraft.player : camera;
    }

    @Override
    public Class<State> getRenderStateClass() { return State.class; }

    @Override
    protected void renderToTexture(State state, PoseStack poses, SubmitNodeCollector collector) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        poses.translate(0, -.2F - state.lift(), 0);
        poses.mulPose(state.rotation());
        CameraRenderState camera = new CameraRenderState();
        camera.orientation = state.camera();
        for (Entry entry : state.entries()) {
            minecraft.getEntityRenderDispatcher().submit(entry.state(), camera,
                    entry.x(), entry.y(), entry.z(), poses, collector);
        }
    }

    @Override
    protected String getTextureLabel() { return "phaze_paper_doll"; }

    public record State(List<Entry> entries, Quaternionf rotation, Quaternionf camera, float lift,
                        int x0, int y0, int x1, int y1, float scale,
                        @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
            implements PictureInPictureRenderState { }

    public record Entry(EntityRenderState state, double x, double y, double z) { }
}
