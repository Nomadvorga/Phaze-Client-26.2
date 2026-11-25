package vorga.phazeclient.gui26;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import vorga.phazeclient.gui26.hud.HudOverlay;
import vorga.phazeclient.gui26.render.BlurSnapshot;
import vorga.phazeclient.gui26.render.ColorCorrectionPass;
import vorga.phazeclient.gui26.render.MotionBlurPass;
import vorga.phazeclient.gui26.render.ChunkAnimatorRuntime;
import vorga.phazeclient.gui26.mainmenu.PhazeMainMenuScreen;
import vorga.phazeclient.gui26.remote.RemoteRulesService;
import vorga.phazeclient.gui26.remote.HolyWorldFeatureControlService;
import vorga.phazeclient.gui26.worldcolor.WorldColorTerrainSync;
import vorga.phazeclient.gui26.cosmetics.CosmeticsSyncService;
import vorga.phazeclient.gui26.cosmetics.bridge.PhazePulseGraffitiRenderer;
import vorga.phazeclient.gui26.cosmetics.bridge.PhazePulsePetRenderer;

/** Main client entry point for PhazeClient on Minecraft 26.2. */
public final class PhazeClient implements ClientModInitializer {
    private boolean openKeyWasDown;
    private boolean autoTestScreenOpened;

    @Override
    public void onInitializeClient() {
        // The override imports sodium:* shader includes and must never be
        // visible to ShaderManager on installations without Sodium.
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded("sodium")) {
            loader.getModContainer("phazeclient").ifPresent(container ->
                    ResourceManagerHelper.registerBuiltinResourcePack(
                            Identifier.fromNamespaceAndPath("phazeclient", "phaze_sodium"),
                            container,
                            ResourcePackActivationType.ALWAYS_ENABLED));
        }
        ConfigProfileService.initialize();
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addFirst(
                Identifier.fromNamespaceAndPath("phaze", "low_health_warning"),
                (graphics, delta) -> CombatFeedbackRuntime.renderLowHealth(graphics));
        HudOverlay.register();
        WorldModuleRenderer.register();
        ChunkAnimatorRuntime.register();
        PhazePulsePetRenderer.register();
        PhazePulseGraffitiRenderer.register();
        HolyWorldFeatureControlService.getInstance().init();
        RemoteRulesService.getInstance().start();
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> {
            ExternalShutdownCompat.stopMusicPlayer();
            ConfigProfileService.saveActive();
            PhazeRuntime.save();
            HudOverlay.close();
            BlurSnapshot.close();
            ColorCorrectionPass.close();
            MotionBlurPass.close();
            RemoteRulesService.getInstance().close();
        });
        // Music Player 2.7.1-dev.2 can miss Fabric's stopping callback and
        // leave a non-daemon Audio Player thread alive after post-main. The
        // shutdown hook is a last fallback for Alt+F4/window-close paths.
        Runtime.getRuntime().addShutdownHook(new Thread(
                ExternalShutdownCompat::stopMusicPlayer,
                "Phaze-MusicPlayer-Shutdown-Compat"));
    }

    private void onEndTick(Minecraft minecraft) {
        PhazeRuntime.tick();
        PhazeRuntime.tickBinds(minecraft);
        CombatFeedbackRuntime.tick(minecraft);
        RemoteRulesService.getInstance().tick(minecraft);
        HudOverlay.tick(minecraft);
        ClientModuleHooks.tick(minecraft);
        UtilityModuleRuntime.tick(minecraft);
        GameplayAutomationRuntime.tick(minecraft);
        FreeLookRuntime.tick(minecraft);
        InventoryModuleOverlay.tick(minecraft);
        WorldColorTerrainSync.tick(minecraft);
        CosmeticsSyncService.getInstance().tick(minecraft);
        if (PhazeMainMenuScreen.isEnabled()
                && minecraft.level == null
                && minecraft.gui.screen() instanceof TitleScreen
                && !(minecraft.gui.screen() instanceof PhazeMainMenuScreen)) {
            minecraft.gui.setScreen(new PhazeMainMenuScreen());
            return;
        }
        if ("1".equals(System.getenv("PHAZECLIENT_AUTOTEST_LOCK"))
                && !(minecraft.gui.screen() instanceof PhazeGuiScreen)
                && (minecraft.level != null || minecraft.gui.screen() instanceof TitleScreen)) {
            autoTestScreenOpened = true;
            minecraft.gui.setScreen(new PhazeGuiScreen(minecraft.gui.screen()));
            return;
        }
        if (!autoTestScreenOpened
                && "1".equals(System.getenv("PHAZECLIENT_AUTOTEST"))
                && ((minecraft.level != null && minecraft.gui.screen() == null)
                    || minecraft.gui.screen() instanceof TitleScreen)) {
            autoTestScreenOpened = true;
            minecraft.gui.setScreen(new PhazeGuiScreen(minecraft.gui.screen()));
            return;
        }

        boolean openKeyDown = InputConstants.isKeyDown(minecraft.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
        if (openKeyDown && !openKeyWasDown) {
            Screen current = minecraft.gui.screen();
            if (current instanceof PhazeGuiScreen phazeScreen) {
                phazeScreen.onClose();
            } else {
                minecraft.gui.setScreen(new PhazeGuiScreen(current));
            }
        }
        openKeyWasDown = openKeyDown;
    }
}
