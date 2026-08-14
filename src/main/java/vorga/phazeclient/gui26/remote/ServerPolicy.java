package vorga.phazeclient.gui26.remote;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Local mirror of the 1.21.4 server allow matrix and robust host resolver. */
public final class ServerPolicy {
    private static final Map<String, Set<String>> MODULE_SERVERS = Map.ofEntries(
            // Auc Helper intentionally has no whitelist in 1.21.4: servers
            // with a compatible /ah search command are allowed to use it.
            Map.entry("auto_eat", Set.of("fillcube", "funsky", "funtime", "holytime", "skytime", "space-times", "spookytime")),
            Map.entry("auto_respawn", Set.of("funsky", "funtime", "holytime", "skytime", "space-times", "spookytime")),
            Map.entry("autonear", Set.of("funtime")),
            Map.entry("autopotion", Set.of("funtime", "funsky", "holytime", "space-times", "spookytime", "fillcube", "skytime")),
            Map.entry("autoreissue", Set.of("funtime", "skytime")),
            Map.entry("autoswap", Set.of("funtime", "funsky", "holytime", "spookytime", "funtrainer", "skytime")),
            Map.entry("elytrautility", Set.of("funtime", "funsky", "holytime", "spookytime", "funmoon", "skytime", "funtrainer")),
            Map.entry("fast_swap", Set.of("fillcube", "funtime", "space-times")),
            Map.entry("ft_helper", Set.of("funmoon", "funsky", "funtime", "funtrainer", "holytime", "skytime", "space-times", "spookytime")),
            Map.entry("item_scroller", Set.of("funtime", "holyworld", "skytime", "holytime", "funsky", "space-times", "spookytime", "funmoon", "stray")),
            Map.entry("mouseclicker", Set.of("funtime", "funsky", "holytime", "space-times", "spookytime", "funmoon", "fillcube", "skytime", "funtrainer")),
            Map.entry("shifttap", Set.of("funtime", "funmoon", "skytime")),
            Map.entry("trap_timer", Set.of("funsky", "funtime", "funtrainer", "holytime", "skytime", "spookytime"))
    );

    private static volatile String cachedInput;
    private static volatile String cachedHost = "";

    private ServerPolicy() { }

    public static String currentHost() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.isLocalServer()) return "";
        ServerData server = minecraft.getCurrentServer();
        if (server != null && server.ip != null) return stripPort(server.ip);
        var connection = minecraft.getConnection();
        if (connection == null) return "";
        ServerData connectionServer = connection.getServerData();
        if (connectionServer != null && connectionServer.ip != null) return stripPort(connectionServer.ip);
        SocketAddress peer = connection.getConnection().getRemoteAddress();
        return peer instanceof InetSocketAddress address && address.getHostString() != null
                ? stripPort(address.getHostString()) : "";
    }

    public static boolean hasMirroredRule(String moduleId) {
        return moduleId != null && MODULE_SERVERS.containsKey(normalize(moduleId));
    }

    public static boolean isAllowedByMirroredRules(String moduleId) {
        if (moduleId == null || moduleId.isBlank()) return true;
        Set<String> segments = MODULE_SERVERS.get(normalize(moduleId));
        if (segments == null) return true;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.isLocalServer()) return true;
        String host = currentHost();
        if (host.isEmpty()) return true;
        for (String segment : segments) if (containsSegment(host, segment)) return true;
        return false;
    }

    public static boolean isHolyWorld() {
        return containsSegment(currentHost(), "holyworld");
    }

    /** Exact DNS-label match used by server-dependent setting visibility. */
    public static boolean isServerSegment(String segment) {
        return segment != null && containsSegment(currentHost(), normalize(segment));
    }

    private static boolean containsSegment(String host, String segment) {
        if (host == null || host.isEmpty()) return false;
        int start = 0;
        while (start <= host.length()) {
            int end = host.indexOf('.', start);
            if (end < 0) end = host.length();
            if (end - start == segment.length() && host.regionMatches(start, segment, 0, segment.length())) return true;
            if (end == host.length()) return false;
            start = end + 1;
        }
        return false;
    }

    private static String stripPort(String input) {
        if (input.equals(cachedInput)) return cachedHost;
        String value = input.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("[")) {
            int closing = value.indexOf(']');
            value = closing > 0 ? value.substring(1, closing) : value;
        } else {
            int colon = value.indexOf(':');
            if (colon >= 0) value = value.substring(0, colon);
        }
        cachedInput = input;
        cachedHost = value;
        return value;
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
