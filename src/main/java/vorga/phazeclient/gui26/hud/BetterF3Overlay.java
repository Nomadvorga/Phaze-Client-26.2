package vorga.phazeclient.gui26.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The source BetterF3's native-font rows, per-value colours and vanilla backdrop. */
public final class BetterF3Overlay {
    private static final int LABEL = 0xFFAAB7C9;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private BetterF3Overlay() { }

    public static void extract(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;
        var player = minecraft.player;
        BlockPos pos = player.blockPosition();
        boolean color = PhazeRuntime.bool("better_f3", "Color Coding");
        boolean shadow = PhazeRuntime.bool("better_f3", "Text Shadow");
        List<List<Segment>> rows = new ArrayList<>(16);
        if (section("FPS")) {
            int fps = minecraft.getFps();
            rows.add(row("FPS", Integer.toString(fps), color
                    ? fps < 30 ? 0xFFFF5555 : fps < 60 ? 0xFFFFFF55 : fps < 120 ? 0xFF55FF55 : 0xFF55FFFF : -1));
        }
        if (section("Coordinates")) {
            if (PhazeRuntime.enabled("streamer_mode") && PhazeRuntime.bool("streamer_mode", "Hide Coordinates")) {
                rows.add(row("Pos", "hidden", -1));
                rows.add(row("Chunk", "hidden", -1));
            } else {
                rows.add(List.of(new Segment("Pos: ", LABEL),
                        new Segment(String.format(Locale.ROOT, "%.2f", player.getX()), color ? 0xFFFF6B6B : -1),
                        new Segment(" / ", LABEL),
                        new Segment(String.format(Locale.ROOT, "%.2f", player.getY()), color ? 0xFF6BFF6B : -1),
                        new Segment(" / ", LABEL),
                        new Segment(String.format(Locale.ROOT, "%.2f", player.getZ()), color ? 0xFF6B9DFF : -1)));
                rows.add(row("Chunk", (pos.getX() & 15) + " " + (pos.getY() & 15) + " " + (pos.getZ() & 15)
                        + " in [" + (pos.getX() >> 4) + ", " + (pos.getZ() >> 4) + "]", -1));
            }
        }
        if (section("Facing")) {
            String facing = switch (player.getDirection()) {
                case SOUTH -> "South (+Z)";
                case WEST -> "West (-X)";
                case NORTH -> "North (-Z)";
                default -> "East (+X)";
            };
            rows.add(row("Facing", facing + String.format(Locale.ROOT, " (yaw=%.1f, pitch=%.1f)",
                    Mth.wrapDegrees(player.getYRot()), player.getXRot()), -1));
        }
        if (section("Biome")) rows.add(row("Biome", minecraft.level.getBiome(pos).unwrapKey()
                .map(key -> key.identifier().toString()).orElse("unknown"), -1));
        if (section("Light")) rows.add(row("Light", "block=" + minecraft.level.getBrightness(LightLayer.BLOCK, pos)
                + ", sky=" + minecraft.level.getBrightness(LightLayer.SKY, pos), -1));
        if (section("Dimension")) rows.add(row("Dimension", minecraft.level.dimension().identifier().toString(), -1));
        if (section("Server")) {
            String server = minecraft.getCurrentServer() == null ? "Singleplayer" : minecraft.getCurrentServer().ip;
            var info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(player.getUUID());
            int ping = info == null ? -1 : info.getLatency();
            List<Segment> row = new ArrayList<>(row("Server", server, -1));
            if (ping >= 0) {
                row.add(new Segment(" (", LABEL));
                row.add(new Segment(ping + " ms", color ? ping > 200 ? 0xFFFF5555 : ping > 80 ? 0xFFFFFF55 : 0xFF55FF55 : -1));
                row.add(new Segment(")", LABEL));
            }
            rows.add(row);
        }
        if (section("Memory")) {
            Runtime runtime = Runtime.getRuntime();
            long used = runtime.totalMemory() - runtime.freeMemory();
            long maximum = Math.max(1, runtime.maxMemory());
            int percent = (int)(used * 100 / maximum);
            rows.add(List.of(new Segment("Mem: ", LABEL), new Segment(percent + "%",
                            color ? percent >= 80 ? 0xFFFF5555 : percent >= 50 ? 0xFFFFFF55 : 0xFF55FF55 : -1),
                    new Segment(" (" + used / 1_048_576 + " MB / " + maximum / 1_048_576 + " MB)", -1)));
        }
        if (section("Time")) rows.add(row("Time", LocalTime.now().format(TIME), -1));
        if (section("System")) {
            rows.add(row("Java", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")", -1));
            rows.add(row("OS", System.getProperty("os.name") + " " + System.getProperty("os.arch"), -1));
        }
        int lineHeight = PhazeRuntime.bool("better_f3", "Compact Mode") ? 9 : 10;
        int background = minecraft.options.getBackgroundColor(.5F);
        int y = 4;
        for (List<Segment> row : rows) {
            int width = 0;
            for (Segment segment : row) width += minecraft.font.width(segment.text());
            graphics.fill(3, y - 1, 5 + width, y + lineHeight - 1, background);
            int x = 4;
            for (Segment segment : row) {
                graphics.text(minecraft.font, segment.text(), x, y, segment.color(), shadow);
                x += minecraft.font.width(segment.text());
            }
            y += lineHeight;
        }
    }

    private static boolean section(String name) { return PhazeRuntime.multiContains("better_f3", "Sections", name); }
    private static List<Segment> row(String label, String value, int color) {
        return List.of(new Segment(label + ": ", LABEL), new Segment(value, color));
    }
    private record Segment(String text, int color) { }
}
