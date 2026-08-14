package vorga.phazeclient.gui26;

/**
 * The 22 menu themes, ported from the 1.21.4 client.
 *
 * <p>A theme is authored as six seed colours — surface, accent, secondary
 * accent, success accent, primary text, muted text — and the nineteen surfaces
 * the menu actually draws with are derived from them by blending. The blend
 * factors here are the originals, so a given theme resolves to the same colours
 * it did on 1.21.4.
 *
 * <p>Light themes need amplified raise factors: a near-white surface cannot
 * lift visibly with the same blend that makes a dark card read as elevated, so
 * the multiplier keys off perceived surface brightness.
 */
final class MenuPalettes {
    /** Seeds in the same order as the theme list shown in the GUI. */
    private static final int[][] SEEDS = {
            {0xFF24211E, 0xFF5B8CFF, 0xFF4A8A23, 0xFF2FB36E, 0xFFE9E6E2, 0xFF9A958E}, // Lunar Blue
            {0xFF2A231D, 0xFFD9A55A, 0xFF7BB35E, 0xFF52BE7B, 0xFFF0E7DB, 0xFFA89A88}, // Mocha Gold
            {0xFF241E22, 0xFFD779B8, 0xFF7FB7FF, 0xFF4DBF95, 0xFFF0E3EA, 0xFFA7949F}, // Rose Quartz
            {0xFF1D2321, 0xFF53C8A7, 0xFF86C95C, 0xFF37B982, 0xFFE6F0EC, 0xFF94A39D}, // Emerald Frost
            {0xFF1C2326, 0xFF73C9FF, 0xFF7FD6B8, 0xFF4BC38F, 0xFFE3EEF2, 0xFF92A1A8}, // Arctic Mint
            {0xFF241C1D, 0xFFD96874, 0xFFB990E8, 0xFF4DB783, 0xFFF0E4E4, 0xFFA69292}, // Crimson Silk
            {0xFF2A1F1A, 0xFFE58A4F, 0xFFE0B35A, 0xFF62C37D, 0xFFF3E8DD, 0xFFB29B89}, // Solar Ember
            {0xFF1C1B27, 0xFF7C8CFF, 0xFFC27BFF, 0xFF4DC39A, 0xFFE7E6F3, 0xFF9894AC}, // Midnight Bloom
            {0xFF2B241D, 0xFFC79A63, 0xFF6CA7D9, 0xFF58B98A, 0xFFF1E7DA, 0xFFAC9C88}, // Desert Mirage
            {0xFF1D2228, 0xFF5E93E8, 0xFF7AA6FF, 0xFF45B88A, 0xFFE5EBF2, 0xFF92A0AD}, // Sapphire Steel
            {0xFF241D26, 0xFFB67BE3, 0xFFE38DB7, 0xFF52BC8C, 0xFFF0E6F1, 0xFFA596A7}, // Velvet Plum
            {0xFF292220, 0xFFE7A889, 0xFF9CB8FF, 0xFF60BE96, 0xFFF4EAE2, 0xFFB2A094}, // Frosted Peach
            {0xFF20221E, 0xFF7FA36A, 0xFF99B678, 0xFF57BA84, 0xFFE8ECE5, 0xFF98A191}, // Moss Smoke
            {0xFF1A2026, 0xFF74AEFF, 0xFF93C9D8, 0xFF4FC299, 0xFFE4ECF2, 0xFF90A1AC}, // Polar Night
            {0xFFEEEEF2, 0xFF0A84FF, 0xFFAF52DE, 0xFF34C759, 0xFF1C1C1E, 0xFF6E6E73}, // Snow
            {0xFF111114, 0xFFE64545, 0xFFF2A826, 0xFF30D982, 0xFFE8E6E4, 0xFF8A8786}, // Obsidian
            {0xFF171528, 0xFF6E5CFF, 0xFFE060C0, 0xFF4FCFA0, 0xFFE4E0F5, 0xFF9A96B0}, // Nebula
            {0xFF2B1B1C, 0xFFFF7058, 0xFFFFAD93, 0xFF4FC892, 0xFFF4E0DC, 0xFFA88F8A}, // Coral
            {0xFF152623, 0xFF00C9A7, 0xFF7CE0D0, 0xFF52E0A5, 0xFFE0F1ED, 0xFF829791}, // Jade
            {0xFF2A1A1E, 0xFFFF8347, 0xFFFF5B8F, 0xFF5ECC86, 0xFFF5E6DE, 0xFFAA8F89}, // Sunset
            {0xFF20172B, 0xFF9B5AE8, 0xFFCFA0FF, 0xFF4FCFA0, 0xFFEAE0F5, 0xFF9A8DA8}, // Violet
            {0xFF132232, 0xFF2E9FD6, 0xFF3AC7B8, 0xFF3ECC8F, 0xFFE0EDF5, 0xFF829AA8}  // Ocean
    };

    record Palette(int panelBg, int panelBgSoft, int panelHeader, int panelSidebar, int panelContent,
                   int panelChip, int panelRow, int panelRowActive, int cardBg, int cardInner,
                   int cardOptions, int cardDisabled, int border, int borderLight,
                   int textPrimary, int textMuted, int chipActive, int chipNew, int accentGreen) {
    }

    private MenuPalettes() {
    }

    static int count() {
        return SEEDS.length;
    }

    static Palette byIndex(int index) {
        int[] seed = SEEDS[Math.max(0, Math.min(SEEDS.length - 1, index))];
        return preset(seed[0], seed[1], seed[2], seed[3], seed[4], seed[5]);
    }

    private static Palette preset(int surface, int accent, int secondaryAccent, int successAccent,
                                  int textPrimary, int textMuted) {
        int surfaceR = (surface >> 16) & 0xFF;
        int surfaceG = (surface >> 8) & 0xFF;
        int surfaceB = surface & 0xFF;
        boolean lightSurface = (surfaceR + surfaceG + surfaceB) / 3 > 160;

        float raiseMul = lightSurface ? 4.5F : 1.0F;
        float deepAmount = lightSurface ? 0.07F : 0.22F;
        float borderAmount = lightSurface ? 0.18F : 0.34F;
        float borderLightAmount = lightSurface ? 0.22F : 0.42F;

        int deepSurface = blend(surface, 0xFF000000, deepAmount);
        int raisedSurface = blend(surface, 0xFFFFFFFF, 0.035F * raiseMul);
        int header = blend(surface, accent, 0.07F);
        int chipSurface = blend(surface, 0xFFFFFFFF, 0.05F * raiseMul);
        int rowSurface = blend(surface, 0xFFFFFFFF, 0.03F * raiseMul);
        int activeRow = blend(surface, accent, 0.16F);
        int contentSurface = blend(deepSurface, accent, 0.025F);
        int cardSurface = blend(surface, 0xFFFFFFFF, 0.04F * raiseMul);
        int optionSurface = blend(surface, 0xFFFFFFFF, 0.11F * raiseMul);
        int disabledSurface = blend(surface, textMuted, 0.18F);
        int border = withAlpha(blend(surface, textMuted, borderAmount), 0x80);
        int borderLight = withAlpha(blend(surface, textPrimary, borderLightAmount), 0xAA);

        return new Palette(
                withAlpha(blend(surface, accent, 0.04F), 0x9A),
                withAlpha(deepSurface, 0x7C),
                withAlpha(header, 0x78),
                withAlpha(blend(surface, accent, 0.035F), 0x76),
                withAlpha(contentSurface, 0x5C),
                withAlpha(chipSurface, 0xA1),
                withAlpha(rowSurface, 0xA5),
                withAlpha(activeRow, 0xB2),
                withAlpha(cardSurface, 0xAF),
                withAlpha(raisedSurface, 0xA5),
                withAlpha(optionSurface, 0xA8),
                withAlpha(disabledSurface, 0x98),
                border,
                borderLight,
                opaque(textPrimary),
                opaque(textMuted),
                opaque(accent),
                opaque(secondaryAccent),
                opaque(successAccent)
        );
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static int blend(int from, int to, float amount) {
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        int start = opaque(from);
        int end = opaque(to);
        int af = (start >>> 24) & 0xFF, rf = (start >>> 16) & 0xFF, gf = (start >>> 8) & 0xFF, bf = start & 0xFF;
        int at = (end >>> 24) & 0xFF, rt = (end >>> 16) & 0xFF, gt = (end >>> 8) & 0xFF, bt = end & 0xFF;
        int a = (int) (af + (at - af) * amount);
        int r = (int) (rf + (rt - rf) * amount);
        int g = (int) (gf + (gt - gf) * amount);
        int b = (int) (bf + (bt - bf) * amount);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }
}
