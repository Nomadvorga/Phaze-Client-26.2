package vorga.phazeclient.gui26;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Optimized world-space renderers shared by visual modules. */
public final class WorldModuleRenderer {
    private static float[] unitX = new float[0];
    private static float[] unitZ = new float[0];
    private static int cachedSegments;

    private WorldModuleRenderer() { }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldModuleRenderer::collect);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                minecraft -> {
                    vorga.phazeclient.gui26.waypoints.WaypointRenderer26.tick(minecraft);
                    if (minecraft.level == null || !PhazeRuntime.enabled("predictions")) PredictionRenderer26.reset();
                });
    }

    private static void collect(LevelRenderContext context) {
        boolean hitRangeEnabled = PhazeRuntime.enabled("hit_range");
        boolean blockFillEnabled = PhazeRuntime.enabled("block_overlay")
                && PhazeRuntime.text("block_overlay", "Style").equalsIgnoreCase("Filled");
        boolean predictions = PhazeRuntime.enabled("predictions");
        boolean helpers = PhazeRuntime.enabled("ft_helper") || PhazeRuntime.enabled("holyworld_helper");
        boolean borders = PhazeRuntime.enabled("chunk_borders");
        boolean waypoints = PhazeRuntime.enabled("waypoints")
                || PhazeRuntime.bool("waypoints", "Chat Waypoints");
        if (!hitRangeEnabled && !blockFillEnabled && !predictions && !helpers && !borders && !waypoints) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || context.levelState().cameraRenderState == null) return;

        if (blockFillEnabled) submitBlockFill(context, minecraft);
        if (helpers) AbilityHelperRenderer.submit(context, minecraft);
        if (predictions) PredictionRenderer26.submit(context, minecraft);
        if (borders) ChunkBorders26.submit(context, minecraft);
        if (waypoints) vorga.phazeclient.gui26.waypoints.WaypointRenderer26.submit(context, minecraft);
        if (!hitRangeEnabled) return;

        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double maxRender = Math.max(1.0, PhazeRuntime.number("hit_range", "Max Render Distance"));
        double maxRenderSq = maxRender * maxRender;
        boolean nearestOnly = PhazeRuntime.bool("hit_range", "Nearest Only");
        boolean showSelf = PhazeRuntime.bool("hit_range", "Show Self");
        Player nearest = null;
        if (nearestOnly) {
            double search = Math.max(1.0, PhazeRuntime.number("hit_range", "Max Search Distance"));
            double bestSq = search * search;
            for (Player candidate : minecraft.level.players()) {
                if (candidate == minecraft.player || !candidate.isAlive()) continue;
                double distanceSq = minecraft.player.distanceToSqr(candidate);
                if (distanceSq < bestSq) {
                    bestSq = distanceSq;
                    nearest = candidate;
                }
            }
        }

        int segments = Mth.clamp((int)Math.round(PhazeRuntime.number("hit_range", "Circle Segments")), 3, 180);
        ensureCircle(segments);
        float radius = (float)Math.max(.05, PhazeRuntime.number("hit_range", "Radius"));
        float height = (float)PhazeRuntime.number("hit_range", "Height");
        float thickness = (float)Math.max(.01, PhazeRuntime.number("hit_range", "Thickness"));
        String mode = PhazeRuntime.text("hit_range", "Render Mode");
        Vec3 camera = context.levelState().cameraRenderState.pos;

        for (Player player : minecraft.level.players()) {
            if (!player.isAlive() || (!showSelf && player == minecraft.player)) continue;
            if (nearestOnly && player != nearest && player != minecraft.player) continue;
            if (player.distanceToSqr(camera) > maxRenderSq) continue;
            Vec3 position = player.getPosition(partialTick);
            boolean inRange = player != minecraft.player && minecraft.player.distanceToSqr(player) < radius * radius;
            int color = resolveColor(player, inRange, mode);
            submitRing(context, position.subtract(camera), radius, height, thickness, mode, color);
            if (mode.equalsIgnoreCase("Filled")) {
                int alpha = Math.round(Mth.clamp((float)PhazeRuntime.number("hit_range", "Outline Opacity"), 0, 1) * 255);
                submitRing(context, position.subtract(camera), radius, height + .0015F, thickness,
                        "Line", alpha << 24 | color & 0xFFFFFF);
            }
        }
    }

    private static void submitAbilityHelpers(LevelRenderContext context, Minecraft minecraft) {
        ItemStack held = minecraft.player.getMainHandItem();
        if (held.isEmpty()) return;
        String name = held.getHoverName().getString().toLowerCase(Locale.ROOT);
        Vec3 anchor = minecraft.player.position();
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            anchor = Vec3.atCenterOf(hit.getBlockPos()).add(0.0, -.48, 0.0);
        }
        Vec3 camera = context.levelState().cameraRenderState.pos;

        if (PhazeRuntime.enabled("ft_helper")) {
            float radius = 0.0F;
            String ability = null;
            if (held.is(Items.NETHERITE_SCRAP)) {
                if (selected("ft_helper", "Enabled Abilities", "Dragon Trap")
                        && named(name, PhazeRuntime.text("ft_helper", "Dragon Trap Name"))) {
                    radius = 3.0F; ability = "Dragon Trap";
                } else if (selected("ft_helper", "Enabled Abilities", "Trapka")
                        && named(name, PhazeRuntime.text("ft_helper", "Trapka Name"))) {
                    radius = 1.0F; ability = "Trapka";
                }
            } else if ((held.is(Items.ENDER_EYE) && selected("ft_helper", "Enabled Abilities", "Disorientation")
                    && named(name, PhazeRuntime.text("ft_helper", "Disorientation Name")))
                    || (held.is(Items.SUGAR) && selected("ft_helper", "Enabled Abilities", "Revealing Dust")
                    && named(name, PhazeRuntime.text("ft_helper", "Revealing Dust Name")))
                    || (held.is(Items.FIRE_CHARGE) && selected("ft_helper", "Enabled Abilities", "Fire Vortex")
                    && named(name, PhazeRuntime.text("ft_helper", "Fire Vortex Name")))) {
                radius = 10.0F; ability = "Circle";
            } else if (held.is(Items.PHANTOM_MEMBRANE)
                    && selected("ft_helper", "Enabled Abilities", "Divine Aura")
                    && named(name, PhazeRuntime.text("ft_helper", "Divine Aura Name"))) {
                radius = 2.0F; ability = "Divine Aura";
            }
            if (radius > 0.0F) {
                float thickness = (float)Math.max(.02, PhazeRuntime.number("ft_helper", "Circle Thickness"));
                int color = helperColor("ft_helper", "Circle Theme Color", "Circle Color Preset");
                ensureCircle(96);
                submitRing(context, anchor.subtract(camera), radius, .02F, thickness, "Thick", color);
            }
        }

        if (PhazeRuntime.enabled("holyworld_helper")) {
            float radius = 0.0F;
            if (held.is(Items.POPPED_CHORUS_FRUIT)
                    && selected("holyworld_helper", "Enabled Abilities", "Trap")
                    && named(name, PhazeRuntime.text("holyworld_helper", "Trap Name"))) radius = 3.5F;
            else if (selected("holyworld_helper", "Enabled Abilities", "Jake's Lamp")
                    && named(name, PhazeRuntime.text("holyworld_helper", "Jake's Lamp Name"))) radius = 7.5F;
            else if (selected("holyworld_helper", "Enabled Abilities", "Stun")
                    && named(name, PhazeRuntime.text("holyworld_helper", "Stun Name"))) radius = 5.0F;
            else if (selected("holyworld_helper", "Enabled Abilities", "Explosive Trap")
                    && named(name, PhazeRuntime.text("holyworld_helper", "Explosive Trap Name"))) radius = 4.0F;
            if (radius > 0.0F) {
                int base = helperColor("holyworld_helper", "Theme Color", "Color Preset");
                int opacity = Mth.clamp((int)Math.round(PhazeRuntime.number("holyworld_helper", "Fill Opacity") * 2.55), 0, 255);
                int color = opacity << 24 | base & 0xFFFFFF;
                ensureCircle(96);
                submitRing(context, anchor.subtract(camera), radius, .02F, .12F, "Filled", color);
            }
        }
    }

    private static void submitPrediction(LevelRenderContext context, Minecraft minecraft) {
        ItemStack held = minecraft.player.getMainHandItem();
        Projectile projectile = projectile(held, minecraft);
        if (projectile == null) return;
        Vec3 position = minecraft.player.getEyePosition().add(minecraft.player.getLookAngle().scale(.25));
        Vec3 velocity = projectile.velocity();
        List<Vec3> points = new ArrayList<>(160);
        points.add(position);
        HitResult impact = null;
        for (int step = 0; step < 160; step++) {
            Vec3 next = position.add(velocity);
            HitResult trace = minecraft.level.clip(new ClipContext(position, next,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player));
            if (trace.getType() != HitResult.Type.MISS) {
                next = trace.getLocation();
                impact = trace;
                points.add(next);
                break;
            }
            points.add(next);
            position = next;
            velocity = velocity.scale(projectile.drag()).add(0.0, -projectile.gravity(), 0.0);
            if (position.y < minecraft.level.getMinY() - 8) break;
        }
        if (points.size() < 2) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack stack = context.poseStack();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        int color = PhazeRuntime.bool("predictions", "Theme Color")
                ? PhazeRuntime.themeAccent() : helperColor("predictions", "Theme Color", "Color Preset");
        float width = (float)Math.max(1.0, PhazeRuntime.number("predictions", "Line Width"));
        context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.linesTranslucent(),
                (pose, consumer) -> trajectory(consumer, pose, points, 0xFF000000 | color & 0xFFFFFF, width));
        stack.popPose();
        if (impact != null && PhazeRuntime.bool("predictions", "Show Marker")) {
            float radius = (float)Math.max(.1, PhazeRuntime.number("predictions", "Marker Size"));
            float thickness = (float)Math.max(.01, PhazeRuntime.number("predictions", "Circle Thickness"));
            int opacity = Mth.clamp((int)Math.round(PhazeRuntime.number("predictions", "Sphere Opacity") * 2.55), 0, 255);
            ensureCircle(64);
            submitRing(context, impact.getLocation().subtract(camera), radius,
                    (float)PhazeRuntime.number("predictions", "Sphere Y Offset"), thickness,
                    PhazeRuntime.text("predictions", "Marker Style").equalsIgnoreCase("Sphere") ? "Filled" : "Thick",
                    opacity << 24 | color & 0xFFFFFF);
        }
    }

    private static Projectile projectile(ItemStack stack, Minecraft minecraft) {
        float speed;
        double gravity;
        if (stack.is(Items.SNOWBALL) || stack.is(Items.EGG) || stack.is(Items.ENDER_PEARL)) {
            speed = 1.5F; gravity = .03;
        } else if (stack.is(Items.EXPERIENCE_BOTTLE) || stack.is(Items.SPLASH_POTION)
                || stack.is(Items.LINGERING_POTION)) {
            speed = .7F; gravity = .03;
        } else if (stack.is(Items.TRIDENT)) {
            speed = 2.5F; gravity = .05;
        } else if (stack.is(Items.BOW)) {
            int used = minecraft.player.isUsingItem() ? minecraft.player.getTicksUsingItem() : 0;
            float draw = Math.min(1.0F, (used / 20.0F * used / 20.0F + used / 10.0F) / 3.0F);
            if (draw < .1F && PhazeRuntime.bool("predictions", "Predict Held")) draw = 1.0F;
            if (draw < .1F) return null;
            speed = draw * 3.0F; gravity = .05;
        } else if (stack.is(Items.CROSSBOW)) {
            speed = 3.15F; gravity = .05;
        } else return null;
        return new Projectile(minecraft.player.getLookAngle().scale(speed), gravity, .99);
    }

    private static void trajectory(VertexConsumer out, PoseStack.Pose pose, List<Vec3> points, int color, float width) {
        for (int i = 1; i < points.size(); i++) {
            Vec3 a = points.get(i - 1), b = points.get(i);
            out.addVertex(pose, (float)a.x, (float)a.y, (float)a.z).setColor(color)
                    .setNormal(pose, 0, 1, 0).setLineWidth(width);
            out.addVertex(pose, (float)b.x, (float)b.y, (float)b.z).setColor(color)
                    .setNormal(pose, 0, 1, 0).setLineWidth(width);
        }
    }

    private static boolean named(String actual, String configured) {
        if (configured == null || configured.isBlank()) return false;
        String needle = configured.replace("%%", " ").toLowerCase(Locale.ROOT);
        return actual.contains(needle);
    }

    private static boolean selected(String module, String setting, String option) {
        return PhazeRuntime.multiContains(module, setting, option);
    }

    static int helperColor(String module, String themeSetting, String presetSetting) {
        if (PhazeRuntime.bool(module, themeSetting)) return PhazeRuntime.themeAccent();
        return switch (PhazeRuntime.text(module, presetSetting).toLowerCase(Locale.ROOT)) {
            case "red" -> 0xFFFF5555;
            case "orange" -> 0xFFFFA33F;
            case "yellow" -> 0xFFFFD93D;
            case "purple" -> 0xFFB57BFF;
            case "pink" -> 0xFFFF7BC2;
            case "black" -> 0xFF000000;
            default -> 0xFF25B7A3;
        };
    }

    private record Projectile(Vec3 velocity, double gravity, double drag) { }

    private static void submitBlockFill(LevelRenderContext context, Minecraft minecraft) {
        if (!(minecraft.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = hit.getBlockPos();
        BlockState state = minecraft.level.getBlockState(pos);
        if (state.isAir()) return;
        VoxelShape shape = state.getShape(minecraft.level, pos, CollisionContext.of(minecraft.player));
        if (shape.isEmpty()) return;

        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack stack = context.poseStack();
        stack.pushPose();
        stack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        int color = PhazeRuntime.color("block_overlay", "Fill Color", 0x40FFFFFF);
        context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugFilledBox(),
                (pose, consumer) -> shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) ->
                        filledBox(consumer, pose, (float)minX, (float)minY, (float)minZ,
                                (float)maxX, (float)maxY, (float)maxZ, color)));
        stack.popPose();
    }

    private static void filledBox(VertexConsumer out, PoseStack.Pose pose,
                                  float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        // Six independent CCW quads. The 26.2 debug-filled pipeline is
        // translucent and depth-tested, matching the legacy face overlay.
        quad(out, pose, color, x0,y0,z0, x1,y0,z0, x1,y1,z0, x0,y1,z0);
        quad(out, pose, color, x1,y0,z1, x0,y0,z1, x0,y1,z1, x1,y1,z1);
        quad(out, pose, color, x0,y0,z1, x0,y0,z0, x0,y1,z0, x0,y1,z1);
        quad(out, pose, color, x1,y0,z0, x1,y0,z1, x1,y1,z1, x1,y1,z0);
        quad(out, pose, color, x0,y0,z1, x1,y0,z1, x1,y0,z0, x0,y0,z0);
        quad(out, pose, color, x0,y1,z0, x1,y1,z0, x1,y1,z1, x0,y1,z1);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, int color,
                             float ax,float ay,float az, float bx,float by,float bz,
                             float cx,float cy,float cz, float dx,float dy,float dz) {
        out.addVertex(pose, ax, ay, az).setColor(color);
        out.addVertex(pose, bx, by, bz).setColor(color);
        out.addVertex(pose, cx, cy, cz).setColor(color);
        out.addVertex(pose, dx, dy, dz).setColor(color);
    }

    private static void submitRing(LevelRenderContext context, Vec3 offset, float radius, float height,
                                   float thickness, String mode, int color) {
        if ((color >>> 24) == 0) return;
        // Submit callbacks execute later. Capture this frame's table, not mutable global cache fields.
        float[] x = unitX, z = unitZ;
        PoseStack poseStack = context.poseStack();
        poseStack.pushPose();
        poseStack.translate((float)offset.x, (float)offset.y + height, (float)offset.z);
        if (mode.equalsIgnoreCase("Filled")) {
            context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, consumer) -> filled(consumer, pose, radius, color, x, z));
        } else if (mode.equalsIgnoreCase("Thick")) {
            context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, consumer) -> thick(consumer, pose, radius, thickness, color, x, z));
        } else {
            context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.linesTranslucent(),
                    (pose, consumer) -> line(consumer, pose, radius, color, x, z));
        }
        poseStack.popPose();
    }

    private static void line(VertexConsumer consumer, PoseStack.Pose pose, float radius, int color, float[] x, float[] z) {
        for (int i = 0; i < x.length - 1; i++) {
            int next = i + 1;
            float dx = x[next] - x[i], dz = z[next] - z[i];
            float length = Mth.sqrt(dx * dx + dz * dz);
            consumer.addVertex(pose, x[i] * radius, 0.0F, z[i] * radius)
                    .setColor(color).setNormal(pose, dx / length, 0, dz / length).setLineWidth(1.0F);
            consumer.addVertex(pose, x[next] * radius, 0.0F, z[next] * radius)
                    .setColor(color).setNormal(pose, dx / length, 0, dz / length).setLineWidth(1.0F);
        }
    }

    private static void thick(VertexConsumer consumer, PoseStack.Pose pose, float radius, float width, int color, float[] x, float[] z) {
        float inner = Math.max(0.0F, radius - width * .5F);
        float outer = radius + width * .5F;
        for (int i = 0; i < x.length - 1; i++) {
            int next = i + 1;
            vertex(consumer, pose, x[i] * inner, z[i] * inner, color);
            vertex(consumer, pose, x[i] * outer, z[i] * outer, color);
            vertex(consumer, pose, x[next] * outer, z[next] * outer, color);
            vertex(consumer, pose, x[next] * inner, z[next] * inner, color);
        }
    }

    private static void filled(VertexConsumer consumer, PoseStack.Pose pose, float radius, int color, float[] x, float[] z) {
        for (int i = 0; i < x.length - 1; i++) {
            vertex(consumer, pose, 0, 0, color);
            vertex(consumer, pose, x[i] * radius, z[i] * radius, color);
            vertex(consumer, pose, x[i + 1] * radius, z[i + 1] * radius, color);
            vertex(consumer, pose, 0, 0, color);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float z, int color) {
        consumer.addVertex(pose, x, 0.0F, z).setColor(color);
    }

    private static int resolveColor(Player player, boolean inRange, String mode) {
        int color;
        if (PhazeRuntime.bool("hit_range", "Random Colors")) {
            color = 0xFF000000 | player.getName().getString().hashCode();
        } else if (inRange && PhazeRuntime.bool("hit_range", "Color When In Range")) {
            color = PhazeRuntime.color("hit_range", "In Range Color", 0x8000FF00);
        } else {
            color = PhazeRuntime.color("hit_range", "Color", 0x80FF0000);
        }
        return color;
    }

    private static void ensureCircle(int segments) {
        if (segments == cachedSegments) return;
        cachedSegments = segments;
        unitX = new float[segments + 1];
        unitZ = new float[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double angle = Math.PI * 2.0 * i / segments;
            unitX[i] = (float)Math.cos(angle);
            unitZ[i] = (float)Math.sin(angle);
        }
    }
}
