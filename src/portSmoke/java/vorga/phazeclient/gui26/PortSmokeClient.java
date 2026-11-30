package vorga.phazeclient.gui26;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vorga.phazeclient.gui26.cosmetics.CapePhysicsSimulation;
import vorga.phazeclient.gui26.cosmetics.ThreeDSkinsVoxelizer;
import vorga.phazeclient.gui26.mainmenu.PhazeMainMenuScreen;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** Isolated development client; never included in the production jar. */
public final class PortSmokeClient implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("PhazePortSmoke");
    private int tick;
    private int stage;
    private int stageTick;
    private int detail;
    private JsonObject original;
    private PhazeGuiScreen gui;

    @Override
    public void onInitializeClient() {
        if (Boolean.getBoolean("phaze.port.smoke")) ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        try {
            if (++tick > 6000) throw new AssertionError("Smoke test timed out at stage " + stage);
            if (stage == 0) {
                // A fresh run directory opens the 26.2 accessibility onboarding first; skip it so the title screen is reached.
                if (client.gui.screen() instanceof AccessibilityOnboardingScreen) {
                    client.gui.setScreen(new TitleScreen());
                    return;
                }
                // With the custom main menu enabled, Phaze replaces the vanilla title screen on the next tick.
                if (!(client.gui.screen() instanceof TitleScreen || client.gui.screen() instanceof PhazeMainMenuScreen)) return;
                original = PhazeRuntime.snapshot();
                checkCatalogAndConfig();
                checkGeometry();
                gui = new PhazeGuiScreen(client.gui.screen());
                client.gui.setScreen(gui);
                next();
            } else if (stage == 1) {
                // Render every module's real settings, including the newly ported
                // controls. Reflection stays inside this test-only source set.
                if (tick - stageTick < 4) return;
                if (detail < PhazeRuntime.modules().length) {
                    field("detailModule", detail++);
                    field("detailOpen", true);
                    stageTick = tick;
                } else {
                    client.gui.setScreen(new PackSelectionScreen(client.getResourcePackRepository(),
                            ignored -> client.gui.setScreen(new TitleScreen()), client.getResourcePackDirectory(),
                            net.minecraft.network.chat.Component.literal("Phaze pack verification")));
                    next();
                }
            } else if (stage == 2) {
                if (tick - stageTick < 30) return;
                for (int index = 0; index < PhazeRuntime.modules().length; index++) {
                    var module = PhazeRuntime.modules()[index];
                    if (module.category().equals("HUD") || Set.of("three_d_skins", "wave_capes", "chunk_borders",
                            "chunk_animator", "color_correction", "motion_blur", "shiny_pots", "glint_colorizer",
                            "oldanimations", "tnt_countdown", "waypoints").contains(module.id())) PhazeRuntime.setEnabled(index, true);
                }
                new WorldOpenFlows(client, client.getLevelSource()).createFreshLevel("phaze-port-smoke-" + System.currentTimeMillis(),
                        new LevelSettings("Phaze Port Smoke", GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                                true, WorldDataConfiguration.DEFAULT), new WorldOptions(12L, false, false),
                        WorldPresets::createTestWorldDimensions, new TitleScreen());
                next();
            } else if (stage == 3) {
                if (client.player == null || client.level == null) return;
                client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                client.gui.setScreen(null);
                next();
            } else if (stage == 4) {
                if (tick - stageTick < 120) return;
                PhazeRuntime.applySnapshot(original);
                Path result = client.gameDirectory.toPath().resolve("port-smoke-passed.txt");
                Files.writeString(result, "PASS: catalog, config round trip, geometry, every settings page, pack screen, world HUD and render hooks\n");
                LOG.info("PHAZE_PORT_SMOKE_PASS");
                stage = 5;
                client.stop();
            }
        } catch (Throwable failure) {
            LOG.error("PHAZE_PORT_SMOKE_FAIL stage={}", stage, failure);
            try {
                Files.writeString(client.gameDirectory.toPath().resolve("port-smoke-failed.txt"), failure.toString());
                if (original != null) PhazeRuntime.applySnapshot(original);
            } catch (Exception ignored) { }
            stage = 5;
            client.stop();
        }
    }

    private void next() { stage++; stageTick = tick; }

    private void field(String name, Object value) throws Exception {
        Field field = PhazeGuiScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(gui, value);
    }

    private static void checkCatalogAndConfig() {
        Set<String> ids = new HashSet<>();
        for (var module : PhazeRuntime.modules()) {
            require(ids.add(module.id()), "Duplicate module " + module.id());
            for (var setting : module.settings()) {
                require(ids.add(setting.id()), "Duplicate setting " + setting.id());
                if (setting.kind() == LegacyModuleCatalog.Kind.SELECT) {
                    require(setting.options().contains(String.valueOf(setting.defaultValue())), "Invalid default " + setting.id());
                }
            }
        }
        JsonObject fixture = PhazeRuntime.snapshot();
        fixture.getAsJsonObject("binds").addProperty("zoom", 75);
        fixture.getAsJsonObject("global").addProperty("scale", 1.35);
        fixture.getAsJsonObject("global").addProperty("language", 1);
        for (var module : PhazeRuntime.modules()) {
            for (var setting : module.settings()) {
                if (setting.kind() == LegacyModuleCatalog.Kind.TEXT) fixture.getAsJsonObject("values")
                        .addProperty(setting.id(), "Привет / test + %% 🌍");
            }
        }
        JsonObject roundTrip = LegacyConfigCodec.toSnapshot(LegacyConfigCodec.fromSnapshot(fixture));
        require(roundTrip.getAsJsonObject("binds").get("zoom").getAsInt() == 75, "Legacy bind lost");
        require(roundTrip.getAsJsonObject("global").get("scale").getAsDouble() == 1.35, "GUI scale lost");
        for (var entry : fixture.getAsJsonObject("values").entrySet()) {
            require(entry.getValue().equals(roundTrip.getAsJsonObject("values").get(entry.getKey())), "Setting lost: " + entry.getKey());
        }
        LOG.info("Catalog/config checks passed for {} modules", PhazeRuntime.modules().length);
    }

    private static void checkGeometry() {
        CapePhysicsSimulation cape = new CapePhysicsSimulation();
        for (int tick = 0; tick < 100; tick++) {
            cape.updateForTick(tick, .3F, -.1F, .2F, 25, 6, 2, tick > 50, false);
            float before = cape.getLerpX(15, 1);
            cape.updateForTick(tick, 10, 10, 10, 25, 6, 2, false, false);
            require(before == cape.getLerpX(15, 1), "Cape advanced twice within one tick");
            require(Float.isFinite(cape.getSegmentRotation(15, .5F)), "Non-finite cape geometry");
        }
        Identifier id = Identifier.fromNamespaceAndPath("phaze", "port-test-skin");
        try (NativeImage skin = new NativeImage(64, 64, true)) {
            skin.fillRect(0, 0, 64, 64, -1);
            ThreeDSkinsVoxelizer.capture(id, skin);
        }
        var baked = ThreeDSkinsVoxelizer.get(id);
        require(baked != null && baked.hasAny(), "Skin geometry was not captured before image release");
        require(baked == ThreeDSkinsVoxelizer.get(id), "Skin cache rebakes unchanged geometry");
        LOG.info("Cape physics and skin geometry checks passed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
