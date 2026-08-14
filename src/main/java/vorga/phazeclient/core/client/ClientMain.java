package vorga.phazeclient.core.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.glfw.GLFW;
import vorga.phazeclient.implement.menu.MenuScreen;
import vorga.phazeclient.implement.menu.MenuPanoramaRenderer;
import vorga.phazeclient.implement.menu.MenuPanoramaRegistry;
import vorga.phazeclient.implement.features.modules.other.MotionBlur;
import vorga.phazeclient.implement.features.modules.other.ColorCorrection;

public class ClientMain implements ClientModInitializer {
    /**
     * 1.21.11: KeyBinding no longer takes a raw translation-key String for its
     * category - it takes a {@link KeyMapping.Category} record created from an
     * Identifier. The displayed label is derived by the game as
     * {@code Identifier.toTranslationKey("key.category")}, i.e. this category
     * renders as the lang key {@code key.category.phaze.main}
     * (the old key was {@code category.phaze}).
     * TODO(1.21.11): add "key.category.phaze.main" to assets/phaze/lang/*.json
     * (value "Phaze") and drop the now-unused "category.phaze" entry.
     */
    private static final KeyMapping.Category PHAZE_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("phaze", "main"));

    private static final KeyMapping OPEN_MENU_KEY = KeyBindingHelper.registerKeyBinding(
            new KeyMapping(
                    "key.phaze.open_menu",
                    InputConstants.Type.KEYSYM,
                    GLFW.GLFW_KEY_RIGHT_SHIFT,
                    PHAZE_CATEGORY
            )
    );

    private int saveTimer = 0;
    private int preloadTimer = 0;
    private boolean guiPreloaded = false;
    private static final int SAVE_INTERVAL_TICKS = 100;
    private static final int PRELOAD_DELAY_TICKS = 40;

    @Override
    public void onInitializeClient() {
        MenuPanoramaRegistry.ensureDirectoryExists();
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(this::onClientStopping);

        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                MotionBlur.getInstance().shader.reload();
                ColorCorrection.getInstance().shader.reload();
                MenuPanoramaRenderer.onResourcesReloaded();
                MenuPanoramaRegistry.onResourcesReloaded();
            }

            @Override
            public Identifier getFabricId() {
                return Identifier.fromNamespaceAndPath("phazeclient", "shader_reloader");
            }
        });
    }

    private void onClientTick(Minecraft client) {
        while (OPEN_MENU_KEY.consumeClick()) {
            if (client.screen instanceof MenuScreen) {
                client.setScreen(null);
            } else {
                MenuScreen.INSTANCE.openGui();
            }
        }

        if (!guiPreloaded) {
            preloadTimer++;
            if (preloadTimer >= PRELOAD_DELAY_TICKS) {
                MenuScreen.preload();
                guiPreloaded = true;
            }
        }

        saveTimer++;
        if (saveTimer >= SAVE_INTERVAL_TICKS) {
            saveTimer = 0;
        }
    }

    private void onClientStopping(Minecraft client) {
        vorga.phazeclient.core.Main.getInstance().getConfigManager().saveCurrentConfig();
        System.out.println("[Phaze Client] Client stopping, config saved!");
    }
}
