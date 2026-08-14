package vorga.phazeclient.gui26.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.util.Arrays;

/** Keeps the current server favicon decoded and uploaded exactly once per change. */
final class ServerIconCache {
    private static final Identifier UNKNOWN =
            Identifier.withDefaultNamespace("textures/misc/unknown_server.png");
    private static final Identifier DYNAMIC =
            Identifier.fromNamespaceAndPath("phaze", "dynamic/current_server_icon");

    private static String address;
    private static byte[] uploadedBytes;
    private static byte[] rejectedBytes;
    private static boolean registered;

    private ServerIconCache() {
    }

    static Identifier texture(Minecraft minecraft) {
        ServerData server = minecraft == null ? null : minecraft.getCurrentServer();
        if (server == null || server.ip == null || server.ip.isBlank()) {
            release();
            return null;
        }

        if (!server.ip.equals(address)) {
            release();
            address = server.ip;
        }

        byte[] favicon = server.getIconBytes();
        if (favicon == null || favicon.length == 0) return UNKNOWN;
        if (registered && Arrays.equals(uploadedBytes, favicon)) return DYNAMIC;
        if (Arrays.equals(rejectedBytes, favicon)) return UNKNOWN;

        NativeImage image = null;
        try {
            image = NativeImage.read(new ByteArrayInputStream(favicon));
            minecraft.getTextureManager().release(DYNAMIC);
            DynamicTexture texture = new DynamicTexture(() -> "Phaze current server favicon", image);
            image = null; // DynamicTexture owns it from this point.
            minecraft.getTextureManager().register(DYNAMIC, texture);
            texture.upload();
            registered = true;
            uploadedBytes = Arrays.copyOf(favicon, favicon.length);
            rejectedBytes = null;
            return DYNAMIC;
        } catch (Throwable ignored) {
            if (image != null) image.close();
            registered = false;
            uploadedBytes = null;
            rejectedBytes = Arrays.copyOf(favicon, favicon.length);
            return UNKNOWN;
        }
    }

    static void release() {
        if (registered) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null) minecraft.getTextureManager().release(DYNAMIC);
        }
        registered = false;
        address = null;
        uploadedBytes = null;
        rejectedBytes = null;
    }
}
