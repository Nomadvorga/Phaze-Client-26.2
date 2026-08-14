package vorga.phazeclient.gui26.remote;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/** Hashed owner hint used by the cloud-config quota, identical to 1.21.4. */
final class HardwareFingerprint {
    private static volatile String cached;

    private HardwareFingerprint() { }

    static String get() {
        String value = cached;
        if (value != null) return value.isEmpty() ? null : value;
        synchronized (HardwareFingerprint.class) {
            if (cached == null) cached = compute();
            return cached.isEmpty() ? null : cached;
        }
    }

    private static String compute() {
        try {
            List<String> parts = new ArrayList<>();
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                try {
                    if (network.isLoopback() || network.isVirtual() || network.isPointToPoint()) continue;
                    byte[] mac = network.getHardwareAddress();
                    if (mac != null && mac.length > 0) parts.add("mac:" + hex(mac));
                } catch (Throwable ignored) { }
            }
            try { parts.add("host:" + normalize(InetAddress.getLocalHost().getHostName())); }
            catch (Throwable ignored) { parts.add("host:"); }
            parts.add("user:" + normalize(System.getProperty("user.name")));
            parts.add("os:" + normalize(System.getProperty("os.name")) + "/" + normalize(System.getProperty("os.arch")));
            Collections.sort(parts);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("phaze-hwid-v1".getBytes(StandardCharsets.UTF_8));
            for (String part : parts) {
                digest.update((byte)0);
                digest.update(part.getBytes(StandardCharsets.UTF_8));
            }
            return hex(digest.digest());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String hex(byte[] bytes) {
        StringBuilder output = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            output.append(Character.forDigit((value >>> 4) & 15, 16));
            output.append(Character.forDigit(value & 15, 16));
        }
        return output.toString();
    }
}
