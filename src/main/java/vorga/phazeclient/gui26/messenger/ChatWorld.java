package vorga.phazeclient.gui26.messenger;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import vorga.phazeclient.gui26.remote.ServerPolicy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/** Server identity and point-card metadata shared by messenger and world overlays. */
public final class ChatWorld {
    public static final int TEAMMATE_COLOR = 0x7CE38B;
    public static final int PING_COLOR = 0xFFFFD166;
    public static final int ADMIN_PING_COLOR = 0xFFFF4F4F;
    public record Point(String serverKey, String realm, String dimension, int x, int y, int z) { }

    private static volatile Point lastDeath;
    private static boolean wasDead;
    private static long ticks;
    private static String cachedHost;
    private static String cachedKey;

    private ChatWorld() { }

    public static String keyOf(String host) {
        if (host == null) return null;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("phaze-server-v1:" + host).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException unavailable) {
            return null;
        }
    }

    public static String serverKey() {
        String host = ServerPolicy.currentHost();
        if (host == null || host.isBlank()) return null;
        if (host.equals(cachedHost)) return cachedKey;
        cachedKey = keyOf(host);
        cachedHost = host;
        return cachedKey;
    }

    public static String nameableHost() {
        String host = ServerPolicy.currentHost();
        return host != null && host.length() <= 253 && MessengerService.HOST.matcher(host).matches() ? host : null;
    }

    public static String realm() { return AnarchyDetector.current(); }

    public static String worldKey() {
        String key = serverKey();
        String realm = realm();
        return key == null || realm == null ? key : keyOf(ServerPolicy.currentHost() + "#" + realm);
    }

    public static String label(String host, String realm) {
        return host == null ? realm : realm == null ? host : host + " · " + realm;
    }

    public static String serverLabel() { return label(nameableHost(), realm()); }

    public static String dimension() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? null : minecraft.level.dimension().identifier().toString();
    }

    public static Point here() {
        Minecraft minecraft = Minecraft.getInstance();
        String key = serverKey();
        String dimension = dimension();
        if (minecraft.player == null || key == null || dimension == null) return null;
        var pos = minecraft.player.blockPosition();
        return new Point(key, realm(), dimension, pos.getX(), pos.getY(), pos.getZ());
    }

    public static Point lastDeath() {
        Point point = lastDeath;
        return point != null && point.serverKey().equals(serverKey()) ? point : null;
    }

    public static boolean isHere(String key, String dimension) {
        return key != null && key.equals(serverKey()) && dimension != null && dimension.equals(dimension());
    }

    public static boolean isTeammate(String nickname) {
        return nickname != null && !nickname.isEmpty() && MessengerPrefs.get().highlightTeammates()
                && MessengerService.getInstance().getTeammates().contains(nickname.toLowerCase(Locale.ROOT));
    }

    public static JsonObject attachment(String type, Point point) { return attachment(type, point, -1, -1); }

    public static JsonObject attachment(String type, Point point, int color, int display) {
        return attachment(type, point, color, display, nameableHost());
    }

    public static JsonObject attachment(String type, Point point, int color, int display, String server) {
        JsonObject result = new JsonObject();
        result.addProperty("type", type);
        result.addProperty("serverKey", point.serverKey());
        result.addProperty("dimension", point.dimension());
        result.addProperty("x", point.x());
        result.addProperty("y", point.y());
        result.addProperty("z", point.z());
        if (server != null && MessengerService.HOST.matcher(server).matches() && point.serverKey().equals(keyOf(server)))
            result.addProperty("server", server);
        if (AnarchyDetector.isValidLabel(point.realm())) result.addProperty("realm", point.realm());
        if (color >= 0) result.addProperty("color", color & 0xFFFFFF);
        if (display >= 0) result.addProperty("display", display & 15);
        return result;
    }

    /** Called by the host client tick; UI passes whether its messenger page is visible. */
    public static void tick(Minecraft minecraft, boolean messengerVisible) {
        ticks++;
        AnarchyDetector.tick(minecraft);
        if (minecraft.player != null) {
            boolean dead = minecraft.player.isDeadOrDying();
            if (dead && !wasDead) lastDeath = here();
            wasDead = dead;
        } else wasDead = false;
        MessengerService service = MessengerService.getInstance();
        if (!messengerVisible && service.getSelectedConversation() != null) service.selectConversation(null);
        if (minecraft.level == null || serverKey() == null || !MessengerPrefs.get().highlightTeammates()) {
            service.clearTeammates();
        } else if (ticks % 600L == 1L) service.refreshTeammatesAsync();
    }
}
