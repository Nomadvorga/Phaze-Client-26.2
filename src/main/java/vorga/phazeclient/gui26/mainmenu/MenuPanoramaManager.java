package vorga.phazeclient.gui26.mainmenu;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Runtime cubemap loader used by the ported 1.21.4 panorama picker. */
final class MenuPanoramaManager {
    private static final Identifier VANILLA_BASE = Identifier.withDefaultNamespace("textures/gui/title/background/panorama");
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final ExecutorService PREVIEW_EXECUTOR = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "phaze-panorama-preview");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Remote> REMOTES = new LinkedHashMap<>();
    private static final Map<String, DownloadState> DOWNLOADS = new ConcurrentHashMap<>();
    private static final Map<String, Preview> PREVIEWS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> PREVIEW_LOADING = new ConcurrentHashMap<>();
    private static volatile String applied = "";

    static {
        add("Chateau", "chateau.zip", "panorama-assets-v1/chateau.zip");
        add("Castle", "castle.zip", "panorama-assets-v1/castle.zip");
        add("Post-Soviet Night", "post-soviet-night.zip", "panorama-assets-v1/post-soviet-night.zip");
        add("Legacy", "legacy-panorama.zip", "panorama-assets-v2/legacy-panorama.zip");
        add("Classic", "classic-panorama.zip", "panorama-assets-v2/classic-panorama.zip");
        add("1.13", "1-13-panorama.zip", "panorama-assets-v2/1-13-panorama.zip");
        add("1.15", "1-15-panorama.zip", "panorama-assets-v2/1-15-panorama.zip");
        add("1.16", "1-16-panorama.zip", "panorama-assets-v2/1-16-panorama.zip");
        add("1.17", "1-17-panorama.zip", "panorama-assets-v2/1-17-panorama.zip");
        add("1.18", "1-18-panorama.zip", "panorama-assets-v2/1-18-panorama.zip");
        add("1.19", "1-19-panorama.zip", "panorama-assets-v2/1-19-panorama.zip");
        add("1.19 Night", "1-19-night-panorama.zip", "panorama-assets-v2/1-19-night-panorama.zip");
        add("1.20 Trails & Tales", "1-20-panorama.zip", "panorama-assets-v2/1-20-panorama.zip");
        add("1.20 Night", "1-20-night-panorama.zip", "panorama-assets-v2/1-20-night-panorama.zip");
        add("1.21", "1-21-panorama.zip", "panorama-assets-v2/1-21-panorama.zip");
        add("1.21.5 Spring to Life", "1-21-5-panorama.zip", "panorama-assets-v2/1-21-5-panorama.zip");
        add("1.21.6 Chase the Skies", "1-21-6-panorama.zip", "panorama-assets-v2/1-21-6-panorama.zip");
        add("1.21.9", "1-21-9-panorama.zip", "panorama-assets-v2/1-21-9-panorama.zip");
        add("1.21.11 Mounts of Mayhem", "1-21-11-panorama.zip", "panorama-assets-v2/1-21-11-panorama.zip");
    }

    private MenuPanoramaManager() { }

    static void applyStored(String name) {
        if (name != null && name.equals(applied)) return;
        if ("Vanilla".equals(name)) {
            applyVanilla();
            return;
        }
        Remote remote = REMOTES.get(name);
        if (remote != null && Files.isRegularFile(folder().resolve(remote.file))) {
            if (applyArchive(folder().resolve(remote.file))) applied = name;
            return;
        }
        Path local = findLocal(name);
        if (local != null && applyArchive(local)) applied = name;
    }

    static void activate(String name, Runnable selected) {
        if ("Vanilla".equals(name)) {
            applyVanilla();
            selected.run();
            return;
        }
        Remote remote = REMOTES.get(name);
        if (remote == null) {
            Path local = findLocal(name);
            if (local != null && applyArchive(local)) {
                applied = name;
                selected.run();
            }
            return;
        }
        Path target = folder().resolve(remote.file);
        if (Files.isRegularFile(target)) {
            if (applyArchive(target)) {
                applied = name;
                selected.run();
            }
            return;
        }
        DownloadState state = new DownloadState();
        if (DOWNLOADS.putIfAbsent(name, state) != null) return;
        try {
            Files.createDirectories(folder());
            Path temp = target.resolveSibling(remote.file + ".part");
            Files.deleteIfExists(temp);
            HttpRequest request = HttpRequest.newBuilder(URI.create(remote.url)).GET().build();
            HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).thenAcceptAsync(response -> {
                try (InputStream input = response.body()) {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw new IOException("HTTP " + response.statusCode());
                    }
                    state.totalBytes = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                    try (OutputStream output = Files.newOutputStream(temp)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = input.read(buffer)) >= 0) {
                            if (read == 0) continue;
                            output.write(buffer, 0, read);
                            state.downloadedBytes.addAndGet(read);
                        }
                    }
                    validateArchive(temp);
                    try {
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ignored) {
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    Minecraft.getInstance().execute(() -> {
                        if (applyArchive(target)) {
                            applied = name;
                            selected.run();
                        }
                    });
                } catch (Throwable error) {
                    try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
                } finally {
                    DOWNLOADS.remove(name, state);
                }
            }).exceptionally(error -> {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
                DOWNLOADS.remove(name, state);
                return null;
            });
        } catch (IOException ignored) {
            DOWNLOADS.remove(name, state);
        }
    }

    static boolean isDownloading(String name) {
        return DOWNLOADS.containsKey(name);
    }

    static float downloadProgress(String name) {
        DownloadState state = DOWNLOADS.get(name);
        return state == null ? 0.0F : state.progress();
    }

    static Preview preview(String name) {
        if ("Vanilla".equals(name)) {
            return new Preview(Identifier.withDefaultNamespace("textures/gui/title/background/panorama_0.png"), 256);
        }
        Preview ready = PREVIEWS.get(name);
        if (ready != null) return ready;
        if (PREVIEW_LOADING.putIfAbsent(name, true) != null) return null;
        CompletableFuture.runAsync(() -> loadPreview(name), PREVIEW_EXECUTOR);
        return null;
    }

    static void importArchive(Path source, Consumer<String> selected) {
        if (source == null || !source.getFileName().toString().toLowerCase().endsWith(".zip")) return;
        try {
            Files.createDirectories(folder());
            Path target = folder().resolve(source.getFileName().toString());
            if (!source.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
            if (applyArchive(target)) {
                applied = stem(target);
                selected.accept(stem(target));
            }
        } catch (IOException ignored) {
        }
    }

    static List<String> customNames() {
        List<String> result = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (var files = Files.list(folder())) {
                files.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().toLowerCase().endsWith(".zip"))
                        .filter(p -> REMOTES.values().stream().noneMatch(r -> r.file.equalsIgnoreCase(p.getFileName().toString())))
                        .map(MenuPanoramaManager::stem)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(result::add);
            }
        } catch (IOException ignored) {
        }
        return result;
    }

    static boolean needsDownload(String name) {
        Remote remote = REMOTES.get(name);
        return remote != null && !Files.isRegularFile(folder().resolve(remote.file));
    }

    static boolean isCustom(String name) {
        return REMOTES.get(name) == null && findLocal(name) != null;
    }

    static boolean deleteCustom(String name) {
        Path local = findLocal(name);
        if (local == null || REMOTES.containsKey(name)) return false;
        try {
            Files.deleteIfExists(local);
            Preview preview = PREVIEWS.remove(name);
            if (preview != null) Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(preview.id));
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean applyArchive(Path archive) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.getTextureManager().registerAndLoad(VANILLA_BASE, new ZipCubeMapTexture(VANILLA_BASE, archive));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void validateArchive(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (int face = 0; face < 6; face++) {
                if (findEntry(zip, "panorama_" + face + ".png") == null) {
                    throw new IOException("Missing panorama face " + face);
                }
            }
        }
    }

    static void applyVanilla() {
        try {
            Minecraft.getInstance().getTextureManager().registerAndLoad(VANILLA_BASE, new CubeMapTexture(VANILLA_BASE));
            applied = "Vanilla";
        } catch (Throwable ignored) {
        }
    }

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("Phaze").resolve("Panoramas");
    }

    private static Path findLocal(String name) {
        if (name == null || name.isBlank()) return null;
        try (var files = Files.list(folder())) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".zip"))
                    .filter(p -> stem(p).equalsIgnoreCase(name)).findFirst().orElse(null);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String stem(Path path) {
        String file = path.getFileName().toString();
        return file.toLowerCase().endsWith(".zip") ? file.substring(0, file.length() - 4) : file;
    }

    private static void add(String name, String file, String releasePath) {
        REMOTES.put(name, new Remote(file,
                "https://github.com/Nomadvorga/phaze-client/releases/download/" + releasePath,
                "https://github.com/Nomadvorga/phaze-client/releases/download/"
                        + releasePath.substring(0, releasePath.lastIndexOf('/') + 1)
                        + releasePath.substring(releasePath.lastIndexOf('/') + 1, releasePath.length() - 4) + "-preview.png"));
    }

    private static void loadPreview(String name) {
        try {
            Remote remote = REMOTES.get(name);
            NativeImage image;
            if (remote != null) {
                Path previews = folder().resolve(".previews");
                Files.createDirectories(previews);
                Path cached = previews.resolve(remote.file.substring(0, remote.file.length() - 4) + ".png");
                if (!Files.isRegularFile(cached)) {
                    Path temp = Files.createTempFile(previews, "preview-", ".png");
                    HttpResponse<Path> response = HTTP.send(HttpRequest.newBuilder(URI.create(remote.previewUrl)).GET().build(),
                            HttpResponse.BodyHandlers.ofFile(temp));
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        Files.deleteIfExists(temp);
                        return;
                    }
                    Files.move(temp, cached, StandardCopyOption.REPLACE_EXISTING);
                }
                try (InputStream input = Files.newInputStream(cached)) {
                    image = NativeImage.read(input);
                }
            } else {
                Path archive = findLocal(name);
                if (archive == null) return;
                try (ZipFile zip = new ZipFile(archive.toFile())) {
                    ZipEntry icon = findEntry(zip, "icon.png");
                    if (icon == null) icon = findEntry(zip, "panorama_0.png");
                    if (icon == null) return;
                    try (InputStream input = zip.getInputStream(icon)) {
                        image = NativeImage.read(input);
                    }
                }
            }
            NativeImage loaded = image;
            Minecraft.getInstance().execute(() -> registerPreview(name, loaded));
        } catch (Throwable ignored) {
        } finally {
            PREVIEW_LOADING.remove(name);
        }
    }

    private static void registerPreview(String name, NativeImage image) {
        try {
            String safe = name.toLowerCase().replaceAll("[^a-z0-9._-]", "_");
            Identifier id = Identifier.fromNamespaceAndPath("phaze", "dynamic/panorama_preview/" + safe);
            DynamicTexture texture = new DynamicTexture(() -> "Phaze panorama preview " + name, image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            texture.upload();
            PREVIEWS.put(name, new Preview(id, Math.max(image.getWidth(), image.getHeight())));
        } catch (Throwable error) {
            image.close();
        }
    }

    private static ZipEntry findEntry(ZipFile zip, String suffix) {
        return zip.stream().filter(e -> !e.isDirectory() && e.getName().replace('\\', '/').endsWith(suffix))
                .findFirst().orElse(null);
    }

    record Preview(Identifier id, int size) { }
    private record Remote(String file, String url, String previewUrl) { }

    private static final class DownloadState {
        private final AtomicLong downloadedBytes = new AtomicLong();
        private volatile long totalBytes = -1L;

        private float progress() {
            long total = totalBytes;
            return total > 0L ? Math.min(1.0F, downloadedBytes.get() / (float)total) : 0.0F;
        }
    }

    private static final class ZipCubeMapTexture extends CubeMapTexture {
        private static final int[] ORDER = {1, 3, 5, 4, 0, 2};
        private final Path archive;

        private ZipCubeMapTexture(Identifier id, Path archive) {
            super(id);
            this.archive = archive;
        }

        @Override
        public TextureContents loadContents(ResourceManager ignored) throws IOException {
            NativeImage strip = null;
            try (ZipFile zip = new ZipFile(archive.toFile())) {
                int width = -1;
                int height = -1;
                for (int layer = 0; layer < ORDER.length; layer++) {
                    ZipEntry entry = find(zip, "panorama_" + ORDER[layer] + ".png");
                    if (entry == null) throw new IOException("Missing panorama face " + ORDER[layer]);
                    try (InputStream input = zip.getInputStream(entry); NativeImage face = NativeImage.read(input)) {
                        if (width < 0) {
                            width = face.getWidth();
                            height = face.getHeight();
                            strip = new NativeImage(width, height * 6, false);
                        }
                        if (face.getWidth() != width || face.getHeight() != height) {
                            throw new IOException("Panorama faces have different dimensions");
                        }
                        face.copyRect(strip, 0, 0, 0, layer * height, width, height, false, true);
                    }
                }
            } catch (Throwable error) {
                if (strip != null) strip.close();
                if (error instanceof IOException io) throw io;
                throw new IOException(error);
            }
            return new TextureContents(strip, new TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0F));
        }

        private static ZipEntry find(ZipFile zip, String suffix) {
            return zip.stream().filter(e -> !e.isDirectory() && e.getName().replace('\\', '/').endsWith(suffix)).findFirst().orElse(null);
        }
    }
}
