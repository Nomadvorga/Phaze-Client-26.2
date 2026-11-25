package vorga.phazeclient.gui26.hud;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.Util;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Resource-pack metadata is observed by identity; ZIP reads and PNG decoding stay off the render thread. */
final class PackDisplayCache {
    private static final Identifier DYNAMIC = Identifier.fromNamespaceAndPath("phaze", "dynamic/pack_display_icon");
    private static final Identifier UNKNOWN = Identifier.withDefaultNamespace("textures/misc/unknown_pack.png");
    private static final PackSource MOD_SOURCE = findModSource();
    private static Collection<Pack> observedPacks;
    private static boolean observedFirst;
    private static boolean observedIgnoreServer;
    private static Pack selectedPack;
    private static Component title = Component.literal("Default");
    private static List<Component> description = List.of();
    private static Identifier icon = UNKNOWN;
    private static int iconWidth = 28;
    private static int iconHeight = 28;
    private static boolean registered;
    private static int generation;
    private static int revision;

    private PackDisplayCache() { }

    static void update(Minecraft minecraft) {
        Collection<Pack> packs = minecraft.getResourcePackRepository().getSelectedPacks();
        boolean first = PhazeRuntime.text("pack_display_hud", "Порядок паков").equals("Первый");
        boolean ignoreServer = PhazeRuntime.bool("pack_display_hud", "Игнорировать серверный пак");
        if (packs == observedPacks && first == observedFirst && ignoreServer == observedIgnoreServer) return;
        observedPacks = packs;
        observedFirst = first;
        observedIgnoreServer = ignoreServer;
        Pack selected = null;
        Pack vanilla = null;
        for (Pack pack : packs) {
            String id = pack.getId();
            if (id.equalsIgnoreCase("vanilla")) {
                vanilla = pack;
                continue;
            }
            PackSource source = pack.getPackSource();
            if (id.equals("fabric") || source != null && source == MOD_SOURCE
                    || source != null && source.getClass().getName().startsWith("net.fabricmc.")) continue;
            if (ignoreServer && (source == PackSource.SERVER || id.toLowerCase(Locale.ROOT).contains("server"))) continue;
            selected = pack;
            if (first) break;
        }
        title = selected == null ? Component.literal("Default") : selected.getTitle();
        description = selected == null || selected.getDescription().getString().isBlank()
                ? List.of() : splitDescription(selected.getDescription());
        Pack iconPack = selected == null ? vanilla : selected;
        if (iconPack != selectedPack) {
            selectedPack = iconPack;
            int request = ++generation;
            CompletableFuture.supplyAsync(() -> loadIcon(iconPack), Util.ioPool())
                    .thenAcceptAsync(image -> applyIcon(minecraft, request, image), minecraft);
        }
        revision++;
    }

    static Component title() { return title; }
    static List<Component> description() { return description; }
    static Identifier icon() { return icon; }
    static int iconWidth() { return iconWidth; }
    static int iconHeight() { return iconHeight; }
    static int revision() { return revision; }

    static void release() {
        generation++;
        if (registered) Minecraft.getInstance().getTextureManager().release(DYNAMIC);
        registered = false;
        selectedPack = null;
        observedPacks = null;
        icon = UNKNOWN;
        iconWidth = iconHeight = 28;
        revision++;
    }

    private static void applyIcon(Minecraft minecraft, int request, NativeImage image) {
        if (request != generation) {
            if (image != null) image.close();
            return;
        }
        if (registered) minecraft.getTextureManager().release(DYNAMIC);
        registered = false;
        icon = UNKNOWN;
        iconWidth = iconHeight = 28;
        if (image != null) {
            int longest = Math.max(image.getWidth(), image.getHeight());
            iconWidth = Math.max(1, Math.round(28.0F * image.getWidth() / longest));
            iconHeight = Math.max(1, Math.round(28.0F * image.getHeight() / longest));
            DynamicTexture texture = new DynamicTexture(() -> "Phaze resource pack icon", image);
            minecraft.getTextureManager().register(DYNAMIC, texture);
            texture.upload();
            registered = true;
            icon = DYNAMIC;
        }
        revision++;
    }

    private static NativeImage loadIcon(Pack pack) {
        if (pack == null) return null;
        try (PackResources resources = pack.open()) {
            var supplier = resources.getRootResource("pack.png");
            if (supplier == null) return null;
            NativeImage image;
            try (InputStream stream = supplier.get()) {
                image = NativeImage.read(NativeImage.Format.RGBA, stream);
            }
            if (missingImage(image)) {
                image.close();
                return null;
            }
            int longest = Math.max(image.getWidth(), image.getHeight());
            if (longest <= 256) return image;
            NativeImage fitted = new NativeImage(NativeImage.Format.RGBA,
                    Math.max(1, Math.round(image.getWidth() * 256.0F / longest)),
                    Math.max(1, Math.round(image.getHeight() * 256.0F / longest)), false);
            try {
                image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), fitted);
                return fitted;
            } catch (RuntimeException failure) {
                fitted.close();
                throw failure;
            } finally {
                image.close();
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static boolean missingImage(NativeImage image) {
        if ((image.getPixel(0, 0) & 0xFFFFFF) != 0xFF00FF) return false;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getPixel(x, y) & 0xFFFFFF) != 0xFF00FF) return false;
            }
        }
        return true;
    }

    private static PackSource findModSource() {
        try {
            Object source = Class.forName("net.fabricmc.fabric.impl.resource.loader.ModResourcePackCreator")
                    .getField("RESOURCE_PACK_SOURCE").get(null);
            return source instanceof PackSource packSource ? packSource : null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static List<Component> splitDescription(Component text) {
        List<Component> lines = new ArrayList<>();
        MutableComponent[] current = {Component.empty()};
        text.visit((style, fragment) -> {
            Style active = style;
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < fragment.length(); i++) {
                char character = fragment.charAt(i);
                if (character == '\u00A7' && i + 1 < fragment.length()) {
                    append(current[0], run, active);
                    ChatFormatting formatting = ChatFormatting.getByCode(fragment.charAt(++i));
                    if (formatting == ChatFormatting.RESET) active = Style.EMPTY;
                    else if (formatting != null) active = formatting.ordinal() <= ChatFormatting.WHITE.ordinal()
                            ? Style.EMPTY.applyFormat(formatting) : active.applyFormat(formatting);
                } else if (character == '\n' || character == '\r') {
                    append(current[0], run, active);
                    if (character == '\r' && i + 1 < fragment.length() && fragment.charAt(i + 1) == '\n') i++;
                    lines.add(current[0]);
                    current[0] = Component.empty();
                } else run.append(character);
            }
            append(current[0], run, active);
            return Optional.empty();
        }, Style.EMPTY);
        lines.add(current[0]);
        return List.copyOf(lines);
    }

    private static void append(MutableComponent line, StringBuilder run, Style style) {
        if (run.isEmpty()) return;
        line.append(Component.literal(run.toString()).setStyle(style));
        run.setLength(0);
    }
}
