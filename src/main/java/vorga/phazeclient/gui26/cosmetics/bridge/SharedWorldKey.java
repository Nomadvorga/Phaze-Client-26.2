package vorga.phazeclient.gui26.cosmetics.bridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.nio.charset.StandardCharsets;
import java.net.InetSocketAddress;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Arrays;

/** Produces a privacy-safe stable key for the multiplayer/LAN world. */
public final class SharedWorldKey {
    public static String get(Minecraft client) {
        if (client == null || client.level == null) return null;
        String connectedAddress = actualAddress(client, true);
        if (connectedAddress != null && connectedAddress.startsWith("local:")) {
            return hash(connectedAddress);
        }
        ServerData info = client.getCurrentServer();
        String address = info != null && info.ip != null && !info.ip.isBlank()
                ? canonicalConfiguredAddress(info.ip)
                : actualAddress(client);
        return hash(address);
    }

    /** Previous key format, used only to migrate already saved placements. */
    public static String legacy(Minecraft client) {
        if (client == null || client.level == null) return null;
        String address = null;
        ServerData info = client.getCurrentServer();
        if (info != null && info.ip != null && !info.ip.isBlank()) {
            address = normalize(info.ip);
        } else if (client.getSingleplayerServer() != null && client.getSingleplayerServer().getPort() > 0) {
            address = "local:" + client.getSingleplayerServer().getPort();
        }
        return hash(address);
    }

    /** Short-lived migration helper for builds that keyed by proxy IP. */
    public static String actual(Minecraft client) {
        return client == null || client.level == null ? null : hash(actualAddress(client, false));
    }

    private static String actualAddress(Minecraft client) {
        return actualAddress(client, true);
    }

    private static String actualAddress(Minecraft client, boolean includeLocalInterfaces) {
        if (client.getConnection() != null) {
            SocketAddress remote = client.getConnection().getConnection().getRemoteAddress();
            if (remote instanceof InetSocketAddress inet) {
                String host = inet.getAddress() == null
                        ? inet.getHostString()
                        : inet.getAddress().getHostAddress();
                if (inet.getAddress() != null && (inet.getAddress().isLoopbackAddress()
                        || includeLocalInterfaces && isThisComputer(inet.getAddress()))) {
                    return "local:" + inet.getPort();
                }
                if (host.contains(":")) host = '[' + host + ']';
                return normalize(host + ':' + inet.getPort());
            }
        }
        if (client.getSingleplayerServer() != null && client.getSingleplayerServer().getPort() > 0) {
            return "local:" + client.getSingleplayerServer().getPort();
        }
        ServerData info = client.getCurrentServer();
        return info == null ? null : normalize(info.ip);
    }

    private static boolean isThisComputer(InetAddress address) {
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String hash(String address) {
        if (address == null || address.isBlank()) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(address.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String canonicalConfiguredAddress(String value) {
        String address = value.trim().toLowerCase(Locale.ROOT);
        if (address.startsWith("localhost:") || address.startsWith("127.0.0.1:")
                || address.startsWith("[::1]:")) return normalize(address);

        String host = address;
        int port = 25565;
        if (address.startsWith("[")) {
            int end = address.indexOf(']');
            if (end > 0) {
                host = address.substring(1, end);
                if (end + 2 < address.length() && address.charAt(end + 1) == ':') {
                    try { port = Integer.parseInt(address.substring(end + 2)); } catch (NumberFormatException ignored) { }
                }
            }
        } else {
            int colon = address.lastIndexOf(':');
            if (colon > 0 && address.indexOf(':') == colon) {
                host = address.substring(0, colon);
                try { port = Integer.parseInt(address.substring(colon + 1)); } catch (NumberFormatException ignored) { }
            }
        }

        if (!host.matches("[0-9.]+") && !isSharedHosting(host)) {
            String[] labels = host.split("\\.");
            int keep = 2;
            if (labels.length >= 3 && isCountrySecondLevel(labels[labels.length - 2])) keep = 3;
            if (labels.length > keep) host = String.join(".", Arrays.copyOfRange(labels, labels.length - keep, labels.length));
        }
        return host + ':' + port;
    }

    private static boolean isCountrySecondLevel(String label) {
        return label.equals("co") || label.equals("com") || label.equals("net")
                || label.equals("org") || label.equals("gov") || label.equals("ac");
    }

    private static boolean isSharedHosting(String host) {
        return host.endsWith(".aternos.me") || host.endsWith(".minehut.gg")
                || host.endsWith(".falixsrv.me") || host.endsWith(".server.pro");
    }

    public static String dimension(Minecraft client) {
        return client == null || client.level == null ? null
                : client.level.dimension().identifier().toString();
    }

    private static String normalize(String value) {
        String address = value.trim().toLowerCase(Locale.ROOT);
        if (address.startsWith("127.0.0.1:")) return "local:" + address.substring(10);
        if (address.startsWith("localhost:")) return "local:" + address.substring(10);
        if (address.startsWith("[::1]:")) return "local:" + address.substring(6);
        return address;
    }

    private SharedWorldKey() { }
}
