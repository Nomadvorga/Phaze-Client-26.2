package vorga.phazeclient.gui26.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Collects cosmetic geometry per render type, then replays it into 26.2's
 * submit-node collector.
 *
 * <p>The cosmetic renderers were written against a buffer source: ask for a
 * layer, get a {@link VertexConsumer}, write to it immediately, repeat for as
 * many layers as the model needs. 26.2 inverts that — geometry is handed a
 * consumer inside a callback, one callback per render type. Recording the
 * vertices and flushing one submission per type keeps every renderer's drawing
 * code untouched while still going through the submit pipeline.
 *
 * <p>Vertices arrive already transformed into camera space by the caller's
 * matrix, so the flush submits against an identity pose to avoid applying the
 * transform twice.
 */
public final class RecordingBufferSource implements CosmeticBufferSource {
    private static final int FLOATS_PER_VERTEX = 9;
    private static final int INTS_PER_VERTEX = 3;

    private final Map<RenderType, Recorder> recorders = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return recorders.computeIfAbsent(type, ignored -> new Recorder());
    }

    public boolean isEmpty() {
        for (Recorder recorder : recorders.values()) {
            if (recorder.vertexCount > 0) return false;
        }
        return true;
    }

    public void flush(SubmitNodeCollector collector) {
        if (recorders.isEmpty()) return;
        PoseStack identity = new PoseStack();
        for (Map.Entry<RenderType, Recorder> entry : recorders.entrySet()) {
            Recorder recorder = entry.getValue();
            if (recorder.vertexCount == 0) continue;
            collector.submitCustomGeometry(identity, entry.getKey(),
                    (pose, consumer) -> recorder.replay(consumer));
        }
        recorders.clear();
    }

    private static final class Recorder implements VertexConsumer {
        private float[] floats = new float[FLOATS_PER_VERTEX * 64];
        private int[] ints = new int[INTS_PER_VERTEX * 64];
        private int vertexCount;

        // Scratch for the vertex currently being assembled. The renderers use
        // the chained form (addVertex then setColor, setUv, ...), so a vertex
        // is only complete once the next one starts or the replay runs.
        private float x, y, z, u, v, nx, ny, nz;
        private int color = -1;
        private int overlay;
        private int light;
        private boolean pending;

        private void commit() {
            if (!pending) return;
            ensureCapacity();
            int f = vertexCount * FLOATS_PER_VERTEX;
            floats[f] = x;
            floats[f + 1] = y;
            floats[f + 2] = z;
            floats[f + 3] = u;
            floats[f + 4] = v;
            floats[f + 5] = nx;
            floats[f + 6] = ny;
            floats[f + 7] = nz;
            int i = vertexCount * INTS_PER_VERTEX;
            ints[i] = color;
            ints[i + 1] = overlay;
            ints[i + 2] = light;
            vertexCount++;
            pending = false;
        }

        private void ensureCapacity() {
            if ((vertexCount + 1) * FLOATS_PER_VERTEX <= floats.length) return;
            float[] grownFloats = new float[floats.length * 2];
            System.arraycopy(floats, 0, grownFloats, 0, floats.length);
            floats = grownFloats;
            int[] grownInts = new int[ints.length * 2];
            System.arraycopy(ints, 0, grownInts, 0, ints.length);
            ints = grownInts;
        }

        private void replay(VertexConsumer consumer) {
            commit();
            for (int vertex = 0; vertex < vertexCount; vertex++) {
                int f = vertex * FLOATS_PER_VERTEX;
                int i = vertex * INTS_PER_VERTEX;
                consumer.addVertex(floats[f], floats[f + 1], floats[f + 2], ints[i],
                        floats[f + 3], floats[f + 4], ints[i + 1], ints[i + 2],
                        floats[f + 5], floats[f + 6], floats[f + 7]);
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            commit();
            this.x = x;
            this.y = y;
            this.z = z;
            this.u = 0.0F;
            this.v = 0.0F;
            this.nx = 0.0F;
            this.ny = 1.0F;
            this.nz = 0.0F;
            this.color = -1;
            this.overlay = 0;
            this.light = 0;
            this.pending = true;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            this.color = (a << 24) | (r << 16) | (g << 8) | b;
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            this.color = color;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.overlay = (v << 16) | (u & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            this.light = (v << 16) | (u & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.nx = x;
            this.ny = y;
            this.nz = z;
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
