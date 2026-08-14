package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.util.Locale;
import java.util.Set;

@Mixin(EditBox.class)
abstract class EditBoxStreamerMixin {
    private static final Set<String> PASSWORD_COMMANDS = Set.of(
            "/login", "/log", "/l", "/register", "/reg", "/changepassword", "/changepass",
            "/password", "/passwd", "/setpassword", "/unregister");

    @Shadow private String value;

    @ModifyVariable(method = "applyFormat", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String phaze$maskPassword(String visibleText) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.gui.screen() instanceof ChatScreen)
                || !PhazeRuntime.enabled("streamer_mode")
                || !PhazeRuntime.bool("streamer_mode", "Hide Passwords")) return visibleText;
        String lower = value.toLowerCase(Locale.ROOT);
        int secretStart = -1;
        for (String command : PASSWORD_COMMANDS) {
            if (lower.startsWith(command + " ")) {
                secretStart = command.length() + 1;
                break;
            }
        }
        if (secretStart < 0) return visibleText;
        int sourceOffset = value.indexOf(visibleText);
        if (sourceOffset < 0) sourceOffset = 0;
        StringBuilder masked = new StringBuilder(visibleText);
        for (int i = 0; i < masked.length(); i++) {
            int absolute = sourceOffset + i;
            char character = masked.charAt(i);
            if (absolute >= secretStart && !Character.isWhitespace(character)) masked.setCharAt(i, '*');
        }
        return masked.toString();
    }
}
