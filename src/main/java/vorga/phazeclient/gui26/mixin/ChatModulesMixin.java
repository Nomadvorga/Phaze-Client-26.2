package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.ClientModuleHooks;
import vorga.phazeclient.gui26.TranslationService;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.TextModuleRuntime;

@Mixin(ChatComponent.class)
abstract class ChatModulesMixin {
    @Shadow @Final private java.util.List<GuiMessage.Line> trimmedMessages;

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component phaze$styledTextModules(Component contents) {
        return TextModuleRuntime.processIncoming(contents);
    }

    @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue", "addRecentChat"},
            constant = @Constant(intValue = 100))
    private int phaze$historyLimit(int vanilla) {
        if (!PhazeRuntime.enabled("chat_helper") || !PhazeRuntime.bool("chat_helper", "Longer Chat History")) return vanilla;
        return Math.max(100, Math.min(10000, (int)Math.round(PhazeRuntime.number("chat_helper", "History Limit"))));
    }

    @Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
    private void phaze$chatModules(Component contents, MessageSignature signature, GuiMessageSource source,
                                   GuiMessageTag tag, CallbackInfo ci) {
        String text = contents.getString();
        if (TranslationService.bypassing()) return;
        ClientModuleHooks.onChat(text);
        if (ClientModuleHooks.shouldCollapseChat(text)) {
            ci.cancel();
            return;
        }
        if (TranslationService.onIncoming(text, signature != null)) ci.cancel();
    }

    @Inject(method = "addMessageToQueue", at = @At("TAIL"))
    private void phaze$rememberNewestLine(GuiMessage message, CallbackInfo ci) {
        if (!trimmedMessages.isEmpty()) ClientModuleHooks.latestChatLine(trimmedMessages.getFirst().addedTime());
    }
}
