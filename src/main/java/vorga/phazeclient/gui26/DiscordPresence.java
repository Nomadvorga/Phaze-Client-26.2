package vorga.phazeclient.gui26;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 1.21.4 Discord activity over Discord's native pipe, without render-thread I/O. */
public final class DiscordPresence {
    private static final String APP_ID = "1500846872087105639";
    private static final String LARGE_IMAGE = "https://i.imgur.com/wJLeuBG.gif";
    private static final String TELEGRAM = "https://t.me/PhazeClient";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Phaze Discord IPC");
        thread.setDaemon(true);
        return thread;
    });
    private static long nextUpdate;
    private static long sessionStarted = System.currentTimeMillis() / 1000L;
    private static long worldStarted = sessionStarted;
    private static boolean inWorld;
    private static boolean lastEnabled;

    private DiscordPresence() { }

    public static void tick(Minecraft minecraft) {
        boolean enabled = PhazeRuntime.enabled("discord_rpc");
        boolean world = minecraft.player != null && minecraft.level != null;
        if (world && !inWorld) worldStarted = System.currentTimeMillis() / 1000L;
        inWorld = world;
        long now = System.nanoTime();
        if (enabled && (now >= nextUpdate || !lastEnabled)) {
            nextUpdate = now + 15_000_000_000L;
            String details = expand(minecraft, PhazeRuntime.text("discord_rpc", "Details"));
            String state = expand(minecraft, PhazeRuntime.text("discord_rpc", "State"));
            boolean hide = !world && PhazeRuntime.bool("discord_rpc", "Hide In Menus");
            String elapsed = PhazeRuntime.text("discord_rpc", "Elapsed Time");
            long timestamp = elapsed.equalsIgnoreCase("World") ? worldStarted
                    : elapsed.equalsIgnoreCase("Session") ? sessionStarted : 0L;
            IO.execute(() -> send(hide ? null : details, hide ? null : state, timestamp));
        } else if (!enabled && lastEnabled) IO.execute(() -> send(null, null, 0L));
        lastEnabled = enabled;
    }

    private static String expand(Minecraft minecraft, String template) {
        String server = minecraft.getCurrentServer() == null ? "Singleplayer"
                : PhazeRuntime.bool("discord_rpc", "Show Server Name")
                ? minecraft.getCurrentServer().ip : "Multiplayer";
        String dimension = minecraft.level == null ? "menu" : minecraft.level.dimension().identifier().getPath();
        String player = minecraft.player == null ? "" : minecraft.player.getGameProfile().name();
        String gamemode = minecraft.gameMode == null ? "?" : minecraft.gameMode.getPlayerMode().getName();
        String health = minecraft.player == null ? "0" : Integer.toString(Math.round(minecraft.player.getHealth()));
        return template.replace("{server}", server).replace("{dimension}", dimension)
                .replace("{player}", player).replace("{gamemode}", gamemode).replace("{health}", health);
    }

    private static void send(String details, String state, long timestamp) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        for (int index = 0; index < 10; index++) {
            try (RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + index, "rw")) {
                JsonObject handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", APP_ID);
                frame(pipe, 0, handshake.toString());

                JsonObject command = new JsonObject();
                command.addProperty("cmd", "SET_ACTIVITY");
                JsonObject args = new JsonObject();
                args.addProperty("pid", ProcessHandle.current().pid());
                if (details == null) args.add("activity", null);
                else {
                    JsonObject activity = new JsonObject();
                    activity.addProperty("details", details);
                    activity.addProperty("state", state);
                    if (timestamp > 0L) {
                        JsonObject timestamps = new JsonObject();
                        timestamps.addProperty("start", timestamp);
                        activity.add("timestamps", timestamps);
                    }
                    JsonObject assets = new JsonObject();
                    assets.addProperty("large_image", LARGE_IMAGE);
                    assets.addProperty("large_text", "Phaze Client");
                    activity.add("assets", assets);
                    com.google.gson.JsonArray buttons = new com.google.gson.JsonArray();
                    JsonObject telegram = new JsonObject();
                    telegram.addProperty("label", "Telegram Channel");
                    telegram.addProperty("url", TELEGRAM);
                    buttons.add(telegram);
                    activity.add("buttons", buttons);
                    args.add("activity", activity);
                }
                command.add("args", args);
                command.addProperty("nonce", UUID.randomUUID().toString());
                frame(pipe, 1, command.toString());
                return;
            } catch (Exception ignored) { }
        }
    }

    private static void frame(RandomAccessFile pipe, int opcode, String json) throws Exception {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        byte[] header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(opcode).putInt(payload.length).array();
        pipe.write(header);
        pipe.write(payload);
    }
}
