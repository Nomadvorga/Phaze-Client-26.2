package vorga.phazeclient.gui26.packs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/** Original two-row preview, using the inspected pack rather than the active stack. */
public final class PackPreviewRenderer {
    private static final PackPreviewCache CACHE = new PackPreviewCache();
    private static final String[] BUCKETS = {"bucket", "lava_bucket", "water_bucket"};
    private static final String[] BOWS = {"bow", "bow_pulling_0", "bow_pulling_1", "bow_pulling_2"};
    private static final String[] TOOLS = {"iron_sword", "iron_pickaxe", "diamond_sword", "diamond_pickaxe", "totem_of_undying"};
    private static String hoveredPack;
    private static long hoveredAt;
    private static long lastRendered;

    private PackPreviewRenderer() { }

    public static void clear() {
        CACHE.clear();
        hoveredPack = null;
        hoveredAt = lastRendered = 0;
    }

    public static void beginFrame() { CACHE.beginFrame(); }

    public static boolean render(GuiGraphicsExtractor graphics, String packId, int x, int y, int width, int height) {
        if (packId == null || packId.isEmpty() || width <= 0 || height <= 0) return false;
        var data = CACHE.get(packId);
        if (data == null) return false;
        var font = Minecraft.getInstance().font;
        long now = System.nanoTime();
        if (!packId.equals(hoveredPack) || now - lastRendered > 500_000_000L) {
            hoveredPack = packId;
            hoveredAt = now;
        }
        lastRendered = now;
        long elapsed = Math.max(0, (now - hoveredAt) / 1_000_000);
        String resolution = data.resolution() > 0 ? data.resolution() + "x" : "-";
        int infoWidth = Math.max(font.width("Res: " + resolution), font.width("Animations: ✓"));
        infoWidth = Math.max(infoWidth, Math.max(font.width("Lightmap: ✓"), font.width("Sounds: ✓")));
        float scale = Math.min((float) width / (187 + infoWidth), (float) height / 44);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y + (height - 44 * scale) / 2);
            graphics.pose().scale(scale, scale);
            var blocks = data.blocksAt(elapsed);
            for (int index = 0; index < 4; index++) icon(graphics, blocks.get(index), index * 18, 3);
            icon(graphics, data.items().get(BUCKETS[PackPreviewAssetLogic.batchIndex(elapsed, BUCKETS.length)]), 72, 3);
            icon(graphics, data.items().get("golden_apple"), 90, 3);
            icon(graphics, data.items().get("ender_pearl"), 108, 3);
            icon(graphics, data.items().get(BOWS[PackPreviewAssetLogic.batchIndex(elapsed, BOWS.length)]), 126, 3);
            for (int index = 0; index < TOOLS.length; index++) icon(graphics, data.items().get(TOOLS[index]), index * 18, 25);
            for (int index = 0; index < 3; index++) icon(graphics, data.hearts().get(index), (5 + index) * 18, 25);
            icon(graphics, data.particles().get("critical_hit"), 144, 25);
            icon(graphics, data.particles().get("enchanted_hit"), 162, 25);
            graphics.fill(181, 1, 182, 43, -1);
            status(graphics, "Res: ", resolution, 1, 0xFF71E58B);
            status(graphics, "Animations: ", data.animations() ? "✓" : "✗", 12, data.animations() ? 0xFF49E879 : 0xFFFF4D4D);
            status(graphics, "Lightmap: ", data.lightmap() ? "✓" : "✗", 23, data.lightmap() ? 0xFF49E879 : 0xFFFF4D4D);
            status(graphics, "Sounds: ", data.sounds() ? "✓" : "✗", 34, data.sounds() ? 0xFF49E879 : 0xFFFF4D4D);
        } finally {
            graphics.pose().popMatrix();
        }
        return true;
    }

    private static void status(GuiGraphicsExtractor graphics, String label, String value, int y, int color) {
        var font = Minecraft.getInstance().font;
        graphics.text(font, label, 186, y, -1, false);
        graphics.text(font, value, 186 + font.width(label), y, color, false);
    }

    private static void icon(GuiGraphicsExtractor graphics, PackPreviewAssets.Sprite sprite, int x, int y) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, sprite.id(), x, y, 0F, 0F,
                16, 16, sprite.width(), sprite.height(), sprite.width(), sprite.height());
    }
}
