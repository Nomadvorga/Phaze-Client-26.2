package vorga.phazeclient.gui26.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import net.minecraft.world.phys.Vec3;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.AnimationEasing;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

/** Per-loaded-column animation clocks. No per-frame allocation and no geometry rebuilds. */
public final class ChunkAnimatorRuntime {
    private static final ConcurrentHashMap<Long, Long> loadedAt = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Float> playerYAtLoad = new ConcurrentHashMap<>();
    /** One renderer-generation clock for each horizontal Sodium region. */
    private static final ConcurrentHashMap<SodiumRegionKey, SodiumRegionClock> sodiumRegionClocks = new ConcurrentHashMap<>();
    /** Vanilla columns waiting for their first completed GPU mesh. */
    private static final Set<Long> armedVanillaColumns = ConcurrentHashMap.newKeySet();
    private static double cameraX;
    private static double cameraY;
    private static double cameraZ;
    private static volatile Object activeLevel;

    private ChunkAnimatorRuntime() { }

    public static void register() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (activeLevel != level) {
                loadedAt.clear();
                playerYAtLoad.clear();
                sodiumRegionClocks.clear();
                armedVanillaColumns.clear();
                activeLevel = level;
            }
            // Matching the 1.21.4 trigger is important: enabling the module
            // must not retroactively animate the already visible world.
            if (!PhazeRuntime.enabled("chunk_animator")) return;
            long key = ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z());
            loadedAt.put(key, System.nanoTime());
            var player = net.minecraft.client.Minecraft.getInstance().player;
            playerYAtLoad.put(key, player == null ? 0.0F : (float)player.getY());
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            if (activeLevel != level) return;
            long key = ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z());
            loadedAt.remove(key);
            playerYAtLoad.remove(key);
            armedVanillaColumns.remove(key);
        });
    }

    /**
     * Offset added to Sodium's already computed camera-relative region origin.
     * Axis: 0=x, 1=y, 2=z. Missing/finished clocks always return zero.
     */
    public static float sodiumRegionOffset(int regionChunkX, int regionChunkY, int regionChunkZ,
                                           long regionCreationTime, int axis) {
        SodiumRegionKey key = new SodiumRegionKey(regionChunkX, regionChunkY, regionChunkZ);
        boolean enabled = PhazeRuntime.enabled("chunk_animator");
        SodiumRegionClock clock = sodiumRegionClocks.get(key);

        // A different creation timestamp means Sodium actually rebuilt this
        // RenderRegion (initial world load, distance streaming, or F3+A).
        // Existing regions are recorded as completed while the module is off,
        // so enabling it never animates the already visible world.
        if (clock == null || clock.creationTime != regionCreationTime) {
            clock = new SodiumRegionClock(regionCreationTime, enabled ? 0L : -1L);
            sodiumRegionClocks.put(key, clock);
        }
        if (!enabled || clock.startedAt < 0L) return 0.0F;

        // The world renderer runs underneath LoadingOverlay. Starting there
        // consumed the complete 600 ms default animation before the player saw
        // the first frame. Keep the clock armed until gameplay is visible.
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (clock.startedAt == 0L
                && (minecraft.gui.overlay() != null || minecraft.gui.screen() != null)) {
            return 0.0F;
        }

        long now = System.nanoTime();
        if (clock.startedAt == 0L) {
            SodiumRegionClock started = new SodiumRegionClock(regionCreationTime, now);
            if (sodiumRegionClocks.replace(key, clock, started)) {
                clock = started;
            } else {
                clock = sodiumRegionClocks.get(key);
                if (clock == null || clock.creationTime != regionCreationTime
                        || clock.startedAt <= 0L) return 0.0F;
            }
        }

        double duration = Math.max(1.0, PhazeRuntime.number("chunk_animator", "Duration"));
        float progress = Math.max(0.0F, Math.min(1.0F,
                (float)((now - clock.startedAt) / 1_000_000.0 / duration)));
        if (progress >= 1.0F) {
            sodiumRegionClocks.replace(key, clock,
                    new SodiumRegionClock(regionCreationTime, -1L));
            return 0.0F;
        }

        float remaining = 1.0F - AnimationEasing.apply(progress,
                PhazeRuntime.text("chunk_animator", "Easing"));
        float distance = (float)PhazeRuntime.number("chunk_animator", "Distance");
        String type = PhazeRuntime.text("chunk_animator", "Animation Type");

        // Sodium has one draw origin per render region rather than one model
        // matrix per section. Scale therefore uses the original 1.21.4 rising
        // reveal trajectory without mutating vertex/section buffers.
        if (type.equalsIgnoreCase("Top")) {
            return axis == 1 ? distance * remaining : 0.0F;
        }
        if (type.equalsIgnoreCase("Scale") || type.equalsIgnoreCase("Bottom")) {
            return axis == 1 ? -distance * remaining : 0.0F;
        }
        if (!type.equalsIgnoreCase("Side")) return 0.0F;
        return switch (PhazeRuntime.text("chunk_animator", "Side").toLowerCase()) {
            case "north" -> axis == 2 ? -distance * remaining : 0.0F;
            case "east" -> axis == 0 ? distance * remaining : 0.0F;
            case "west" -> axis == 0 ? -distance * remaining : 0.0F;
            default -> axis == 2 ? distance * remaining : 0.0F;
        };
    }

    /** Marks a vanilla render column as waiting for its first uploaded mesh. */
    public static void armVanillaSection(long sectionNode) {
        if (!PhazeRuntime.enabled("chunk_animator")) return;
        armedVanillaColumns.add(ChunkPos.pack(
                net.minecraft.core.SectionPos.x(sectionNode),
                net.minecraft.core.SectionPos.z(sectionNode)));
    }

    /** Starts once, when the first mesh in an armed column becomes drawable. */
    public static void vanillaMeshReady(BlockPos origin) {
        if (origin == null || !PhazeRuntime.enabled("chunk_animator")) return;
        long key = ChunkPos.pack(origin.getX() >> 4, origin.getZ() >> 4);
        if (!armedVanillaColumns.remove(key)) return;
        loadedAt.put(key, System.nanoTime());
        var player = net.minecraft.client.Minecraft.getInstance().player;
        playerYAtLoad.put(key, player == null ? 0.0F : (float)player.getY());
    }

    private record SodiumRegionKey(int x, int y, int z) { }
    private record SodiumRegionClock(long creationTime, long startedAt) { }

    /**
     * Packs the World Animator controls into the otherwise unused high bits
     * of Sodium's region id. The terrain shader masks the real id back to
     * sixteen bits before indexing u_SectionTimeInfo, then applies the
     * animation independently for every 16x16 section draw id.
     */
    public static int packSodiumRegionId(int regionId) {
        if (!PhazeRuntime.enabled("chunk_animator")) return regionId & 0xFFFF;

        int distance = (int)Math.round(PhazeRuntime.number("chunk_animator", "Distance"));
        int distanceCode = distance >= 255 ? 127 : Math.max(0, Math.min(126, (distance + 1) / 2));
        int type = switch (PhazeRuntime.text("chunk_animator", "Animation Type").toLowerCase()) {
            case "bottom" -> 1;
            case "side" -> 2;
            case "scale" -> 3;
            default -> 0;
        };
        int side = switch (PhazeRuntime.text("chunk_animator", "Side").toLowerCase()) {
            case "south" -> 1;
            case "east" -> 2;
            case "west" -> 3;
            default -> 0;
        };
        int easing = switch (PhazeRuntime.text("chunk_animator", "Easing").toLowerCase()) {
            case "linear" -> 1;
            case "fast" -> 2;
            case "balanced" -> 3;
            case "back" -> 4;
            case "overshoot" -> 5;
            case "elastic" -> 6;
            case "bounce" -> 7;
            case "ease out" -> 8;
            case "spring" -> 9;
            case "decelerate" -> 10;
            default -> 0;
        };
        return (regionId & 0xFFFF)
                | (distanceCode << 16)
                | (type << 23)
                | (side << 25)
                | (easing << 27)
                | 0x80000000;
    }

    public static Matrix4fc transform(Matrix4fc original, int blockX, int blockY, int blockZ) {
        if (!PhazeRuntime.enabled("chunk_animator")) return original;
        String type = PhazeRuntime.text("chunk_animator", "Animation Type");
        if (type.equalsIgnoreCase("Scale")) {
            float progress = progress(blockX, blockZ);
            if (progress >= .9999F) return original;
            float scale = AnimationEasing.apply(progress, PhazeRuntime.text("chunk_animator", "Easing"));
            float cx = (float)(blockX + 8.0 - cameraX);
            float cy = (float)(blockY + 8.0 - cameraY);
            float cz = (float)(blockZ + 8.0 - cameraZ);
            return new Matrix4f(original).translate(cx, cy, cz)
                    .scale(Math.max(.001F, scale)).translate(-cx, -cy, -cz);
        }
        float progress = progress(blockX, blockZ);
        if (progress >= .9999F) return original;
        float remaining = (float)(1.0 - interpolate(PhazeRuntime.text("chunk_animator", "Easing"), progress));
        if (remaining <= .0001F) return original;
        float x = 0.0F, y = 0.0F, z = 0.0F;
        float distance = (float)PhazeRuntime.number("chunk_animator", "Distance");
        if (type.equalsIgnoreCase("Top") || type.equalsIgnoreCase("Bottom")) {
            long key = ChunkPos.pack(blockX >> 4, blockZ >> 4);
            float registeredPlayerY = playerYAtLoad.getOrDefault(key, (float)cameraY);
            float startWorldY = registeredPlayerY
                    + (type.equalsIgnoreCase("Top") ? distance : -distance);
            y = (startWorldY - blockY) * remaining;
        }
        else if (type.equalsIgnoreCase("Side")) {
            switch (PhazeRuntime.text("chunk_animator", "Side").toLowerCase()) {
                case "north" -> z = -distance * remaining;
                case "east" -> x = distance * remaining;
                case "west" -> x = -distance * remaining;
                default -> z = distance * remaining;
            }
        }
        return new Matrix4f(original).translate(x, y, z);
    }

    public static boolean animating(BlockPos pos) {
        return pos != null && PhazeRuntime.enabled("chunk_animator") && progress(pos.getX(), pos.getZ()) < 1.0F;
    }

    public static void camera(Vec3 position) {
        cameraX = position.x;
        cameraY = position.y;
        cameraZ = position.z;
    }

    private static float progress(int blockX, int blockZ) {
        long key = ChunkPos.pack(blockX >> 4, blockZ >> 4);
        Long start = loadedAt.get(key);
        if (start == null) return 1.0F;
        double duration = Math.max(1.0, PhazeRuntime.number("chunk_animator", "Duration"));
        return Math.max(0.0F, Math.min(1.0F, (float)((System.nanoTime() - start) / 1_000_000.0 / duration)));
    }

    private static double interpolate(String name, double p) {
        return AnimationEasing.apply((float)p, name);
    }

    private static double bounce(double p) {
        double n = 7.5625, d = 2.75;
        if (p < 1.0 / d) return n * p * p;
        if (p < 2.0 / d) { p -= 1.5 / d; return n * p * p + .75; }
        if (p < 2.5 / d) { p -= 2.25 / d; return n * p * p + .9375; }
        p -= 2.625 / d; return n * p * p + .984375;
    }
}
