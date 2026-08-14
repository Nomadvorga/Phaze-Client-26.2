package vorga.phazeclient.gui26;

/**
 * Live menu colours for the selected theme.
 *
 * <p>These stay plain static fields rather than becoming accessor calls so
 * every existing draw site keeps reading them the same way; {@link #apply} swaps
 * the whole set when the theme changes.
 *
 * <p>{@link #ENABLED} and {@link #DISABLED} are deliberately excluded from the
 * theme. A module's state badge has to mean the same thing in every theme, so
 * green stays green and red stays red no matter which palette is active.
 */
public final class LegacyPalette {
    /** Module state badge. Fixed on purpose — see the class note. */
    static final int ENABLED = 0xFF50DCA4;
    static final int DISABLED = 0xFFA01E40;

    static int PANEL = 0xF21A3839;
    static int HEADER = 0xF51C3D3E;
    static int SIDEBAR = 0xF5183534;
    static int CONTENT = 0xFF1B3635;
    static int ROW = 0xF51A3735;
    static int ROW_HOVER = 0xFF214541;
    static int ROW_ACTIVE = 0xFF134B44;
    static int CARD = 0xF51B3633;
    static int CARD_HOVER = 0xFF213E3A;
    static int OPTIONS = 0xFF203D39;
    static int CHIP = 0xFF21423F;
    static int BORDER = 0xFF31514E;
    static int BORDER_HOVER = 0xFF3E6A63;
    static int TEXT = 0xFFE1EFEB;
    static int MUTED = 0xFF879B95;
    static int DIM = 0x88020B0B;
    static int ACTIVE = 0xFF108B7D;
    static int BLACK = 0xFF0B1B1A;

    private static int appliedTheme = Integer.MIN_VALUE;

    private LegacyPalette() {
    }

    /** Re-resolves the palette when the selected theme changed. Cheap to call per frame. */
    public static void apply(int theme) {
        if (theme == appliedTheme) return;
        appliedTheme = theme;
        MenuPalettes.Palette p = MenuPalettes.byIndex(theme);
        PANEL = p.panelBg();
        HEADER = p.panelHeader();
        SIDEBAR = p.panelSidebar();
        CONTENT = p.panelContent();
        ROW = p.panelRow();
        ROW_HOVER = p.cardInner();
        ROW_ACTIVE = p.panelRowActive();
        CARD = p.cardBg();
        CARD_HOVER = p.cardInner();
        OPTIONS = p.cardOptions();
        CHIP = p.panelChip();
        BORDER = p.border();
        BORDER_HOVER = p.borderLight();
        TEXT = p.textPrimary();
        MUTED = p.textMuted();
        DIM = p.cardDisabled();
        ACTIVE = p.chipActive();
        BLACK = p.panelBgSoft();
    }
}
