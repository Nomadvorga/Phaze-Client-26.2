package vorga.phazeclient.gui26;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** 26.2 port of FreeLook's decoupled player/camera rotation. */
public final class FreeLookRuntime {
    private static boolean active;
    private static boolean keyWasDown;
    private static boolean perspectiveWasDown;
    private static float anchorYaw;
    private static float anchorPitch;
    private static float lookYaw;
    private static float lookPitch;
    private static CameraType previousCamera = CameraType.FIRST_PERSON;

    private FreeLookRuntime() { }

    public static void tick(Minecraft minecraft) {
        if (minecraft.player == null || !PhazeRuntime.enabled("freelook")) {
            deactivate(minecraft);
            return;
        }
        int key = (int)Math.round(PhazeRuntime.number("freelook", "Keybind"));
        boolean keyDown = BindKeyUtil.down(minecraft, key);
        boolean hold = PhazeRuntime.bool("freelook", "Hold");
        if (hold) {
            if (keyDown && !active) activate(minecraft);
            else if (!keyDown && active) deactivate(minecraft);
        } else if (keyDown && !keyWasDown) {
            if (active) deactivate(minecraft); else activate(minecraft);
        }
        keyWasDown = keyDown;

        boolean perspectiveDown = minecraft.options.keyTogglePerspective.isDown();
        if (active && perspectiveDown && !perspectiveWasDown) deactivate(minecraft);
        perspectiveWasDown = perspectiveDown;
        if (active) {
            minecraft.player.setYRot(anchorYaw);
            minecraft.player.setXRot(anchorPitch);
        }
    }

    private static void activate(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.gui.screen() != null) return;
        anchorYaw = minecraft.player.getYRot();
        anchorPitch = minecraft.player.getXRot();
        lookYaw = anchorYaw;
        lookPitch = anchorPitch;
        previousCamera = minecraft.options.getCameraType();
        minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        active = true;
    }

    private static void deactivate(Minecraft minecraft) {
        if (!active) return;
        if (minecraft.player != null) {
            minecraft.player.setYRot(anchorYaw);
            minecraft.player.setXRot(anchorPitch);
        }
        minecraft.options.setCameraType(previousCamera);
        active = false;
    }

    public static boolean consumeLook(double yawDelta, double pitchDelta) {
        if (!active) return false;
        lookYaw += (float)(yawDelta * .15D);
        lookPitch = Mth.clamp(lookPitch + (float)(pitchDelta * .15D), -90.0F, 90.0F);
        return true;
    }

    public static boolean active() {
        return active;
    }

    public static float yaw() {
        return lookYaw;
    }

    public static float pitch() {
        return lookPitch;
    }
}
