package vorga.phazeclient.gui26.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import vorga.phazeclient.gui26.PhazeRuntime;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** HolyWorld liteapi feature-control protocol, ported without changing its wire format. */
public final class HolyWorldFeatureControlService {
    private static final String METHOD = "checkFeatures";
    private static final long REQUEST_COOLDOWN_MS = 10_000L;
    private static final HolyWorldFeatureControlService INSTANCE = new HolyWorldFeatureControlService();

    private final AtomicBoolean initialized = new AtomicBoolean();
    private final AtomicLong lastRequestAt = new AtomicLong();
    private final Set<String> disabledFeatures = ConcurrentHashMap.newKeySet();

    private HolyWorldFeatureControlService() { }

    public static HolyWorldFeatureControlService getInstance() {
        return INSTANCE;
    }

    public void init() {
        if (!initialized.compareAndSet(false, true)) return;
        PayloadTypeRegistry.serverboundPlay().register(HolyWorldPayload.ID, HolyWorldPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HolyWorldPayload.ID, HolyWorldPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HolyWorldPayload.ID,
                (payload, context) -> context.client().execute(() -> accept(payload.json())));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            disabledFeatures.clear();
            lastRequestAt.set(0L);
            requestFeatureStatus("");
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> disabledFeatures.clear());
    }

    public boolean isFeatureDisabled(String featureName) {
        return ServerPolicy.isHolyWorld() && disabledFeatures.contains(normalize(featureName));
    }

    public Set<String> disabledFeatures() {
        return Collections.unmodifiableSet(disabledFeatures);
    }

    public void requestFeatureStatus(String featureName) {
        if (!ServerPolicy.isHolyWorld() || !ClientPlayNetworking.canSend(HolyWorldPayload.ID)) return;
        long now = System.currentTimeMillis();
        long previous = lastRequestAt.get();
        if (now - previous < REQUEST_COOLDOWN_MS || !lastRequestAt.compareAndSet(previous, now)) return;

        JsonObject request = new JsonObject();
        request.addProperty("method", METHOD);
        request.addProperty("id", UUID.randomUUID().toString());
        JsonObject payload = new JsonObject();
        payload.addProperty("client", "phaze-client");
        JsonArray features = new JsonArray();
        PhazeRuntime.moduleIds().forEach(features::add);
        String requested = normalize(featureName);
        if (!requested.isEmpty() && !PhazeRuntime.moduleIds().contains(requested)) features.add(requested);
        payload.add("features", features);
        request.add("payload", payload);
        ClientPlayNetworking.send(new HolyWorldPayload(request.toString()));
    }

    private void accept(String json) {
        if (!ServerPolicy.isHolyWorld()) {
            disabledFeatures.clear();
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return;
            JsonObject object = parsed.getAsJsonObject();
            if (!object.has("ok") || !object.get("ok").getAsBoolean()) return;
            JsonElement payload = object.get("payload");
            if (payload == null || !payload.isJsonObject()) return;
            JsonElement blocklist = payload.getAsJsonObject().get("blocklist");
            if (blocklist == null || !blocklist.isJsonArray()) return;
            Set<String> next = ConcurrentHashMap.newKeySet();
            for (JsonElement entry : blocklist.getAsJsonArray()) {
                if (entry != null && !entry.isJsonNull()) {
                    String id = normalize(entry.getAsString());
                    if (!id.isEmpty()) next.add(id);
                }
            }
            disabledFeatures.clear();
            disabledFeatures.addAll(next);
        } catch (Throwable ignored) {
            // Malformed server payloads are fail-open, as in 1.21.4.
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public record HolyWorldPayload(String json) implements CustomPacketPayload {
        public static final Type<HolyWorldPayload> ID =
                new Type<>(Identifier.fromNamespaceAndPath("liteapi", "feature-control"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HolyWorldPayload> CODEC =
                StreamCodec.ofMember(
                        (value, buffer) -> buffer.writeBytes(value.json().getBytes(StandardCharsets.UTF_8)),
                        buffer -> {
                            byte[] bytes = new byte[buffer.readableBytes()];
                            buffer.readBytes(bytes);
                            return new HolyWorldPayload(new String(bytes, StandardCharsets.UTF_8));
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }
}
