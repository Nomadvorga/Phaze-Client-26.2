package vorga.phazeclient.gui26;

import java.lang.reflect.Method;
import java.util.Map;

/** Narrow shutdown compatibility for optional third-party client mods. */
final class ExternalShutdownCompat {
    private static volatile boolean stopped;

    private ExternalShutdownCompat() { }

    static synchronized void stopMusicPlayer() {
        if (stopped) return;
        stopped = true;

        // Use reflection so Phaze does not acquire a hard dependency on the
        // optional Music Player mod or its dynamically loaded Lavaplayer jar.
        try {
            Class<?> manager = Class.forName(
                    "info.u_team.music_player.musicplayer.MusicPlayerManager",
                    false, ExternalShutdownCompat.class.getClassLoader());
            Object player = manager.getMethod("getPlayer").invoke(null);
            if (player != null) {
                Method getTrackManager = player.getClass().getMethod("getTrackManager");
                Object trackManager = getTrackManager.invoke(player);
                if (trackManager != null) {
                    trackManager.getClass().getMethod("stop").invoke(trackManager);
                }
            }
        } catch (ClassNotFoundException ignored) {
            return;
        } catch (Throwable ignored) {
            // A dev build can change implementation classes. The targeted
            // interrupt below still releases its known non-daemon output loop.
        }

        for (Map.Entry<Thread, StackTraceElement[]> entry
                : Thread.getAllStackTraces().entrySet()) {
            Thread thread = entry.getKey();
            if (!thread.isAlive() || !"Audio Player".equals(thread.getName())) continue;
            boolean musicPlayerThread = false;
            for (StackTraceElement frame : entry.getValue()) {
                if (frame.getClassName().startsWith(
                        "info.u_team.music_player.lavaplayer.output.AudioOutput")) {
                    musicPlayerThread = true;
                    break;
                }
            }
            if (musicPlayerThread) thread.interrupt();
        }
    }
}
