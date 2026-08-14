package vorga.phazeclient.gui26.worldcolor;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Tracks which world-colour target the renderer is currently inside.
 *
 * <p>26.2 submits models through one shared collector, so the submit hook
 * cannot tell a player apart from a mob by its arguments alone. The entity
 * dispatcher brackets each entity with a scope and the submit hook reads it
 * back. Kept thread-local because render-state extraction can run off the
 * render thread.
 */
public final class WorldColorScope {
    private static final ThreadLocal<Deque<WorldColor.Target>> STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    private WorldColorScope() {
    }

    public static void push(WorldColor.Target target) {
        STACK.get().push(target == null ? WorldColor.Target.NONE : target);
    }

    public static void pop() {
        Deque<WorldColor.Target> stack = STACK.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
    }

    public static WorldColor.Target current() {
        Deque<WorldColor.Target> stack = STACK.get();
        return stack.isEmpty() ? WorldColor.Target.NONE : stack.peek();
    }
}
