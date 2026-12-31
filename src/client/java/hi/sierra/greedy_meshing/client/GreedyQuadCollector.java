package hi.sierra.greedy_meshing.client;

// 26.4 stores terrain per face rather than per vertex, so neither vanilla nor Sodium hands out a
// VertexConsumer for chunk geometry any more. The greedy emitters still describe a quad one corner at
// a time; this gathers the four corners and passes the finished quad to the renderer's own writer.
//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.VertexConsumer;

public abstract class GreedyQuadCollector implements VertexConsumer {
    protected final float[] x = new float[4];
    protected final float[] y = new float[4];
    protected final float[] z = new float[4];
    protected final float[] u = new float[4];
    protected final float[] v = new float[4];
    // ARGB. Alpha is the greedy face/sprite marker (see GreedySpriteSupport.mergedFaceAlpha), or 255.
    protected final int[] color = new int[4];
    protected final int[] light = new int[4];
    protected float normalX;
    protected float normalY;
    protected float normalZ;
    private int corner;

    // Called once all four corners are in.
    protected abstract void emitQuad();

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        this.x[corner] = x;
        this.y[corner] = y;
        this.z[corner] = z;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return setColor((alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | (blue & 0xFF));
    }

    @Override
    public VertexConsumer setColor(int argb) {
        color[corner] = argb;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        this.u[corner] = u;
        this.v[corner] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        light[corner] = (u & 0xFFFF) | (v & 0xFFFF) << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }

    // The normal is always the last attribute the emitters set, so it completes the corner.
    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        normalX = x;
        normalY = y;
        normalZ = z;
        if (++corner == 4) {
            corner = 0;
            emitQuad();
        }
        return this;
    }
}
*///?}
