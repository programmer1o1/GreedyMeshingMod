package hi.sierra.greedy_meshing.client;

//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

// Writes greedy quads into vanilla's per-face terrain format. The quad's shape is stored relative to
// its first block, so equal-sized merged faces share one entry in the section's shape table.
public final class GreedySectionQuadConsumer extends GreedyQuadCollector {
    private GreedyTerrainBuffer target;

    public GreedySectionQuadConsumer target(SectionBufferBuilder builder) {
        this.target = (GreedyTerrainBuffer) builder;
        return this;
    }

    public void release() {
        this.target = null;
    }

    @Override
    protected void emitQuad() {
        int originX = origin(x);
        int originY = origin(y);
        int originZ = origin(z);
        BakedQuad shape = new BakedQuad(
                corner(0, originX, originY, originZ), corner(1, originX, originY, originZ),
                corner(2, originX, originY, originZ), corner(3, originX, originY, originZ),
                UVPair.pack(u[0], v[0]), UVPair.pack(u[1], v[1]), UVPair.pack(u[2], v[2]), UVPair.pack(u[3], v[3]),
                direction(), null
        );
        target.greedyMeshing$addQuad(shape, originX, originY, originZ, color, light);
    }

    private Vector3f corner(int i, int originX, int originY, int originZ) {
        return new Vector3f(x[i] - originX, y[i] - originY, z[i] - originZ);
    }

    // The face position is packed into a byte that cannot hold every negative value, and crack-skirted
    // corners sit just outside the section, so keep the origin on a block inside it.
    private static int origin(float[] axis) {
        float min = Math.min(Math.min(axis[0], axis[1]), Math.min(axis[2], axis[3]));
        return Math.max(0, Math.min(15, Math.round(min)));
    }

    private Direction direction() {
        if (normalY != 0.0f) return normalY > 0.0f ? Direction.UP : Direction.DOWN;
        if (normalX != 0.0f) return normalX > 0.0f ? Direction.EAST : Direction.WEST;
        return normalZ > 0.0f ? Direction.SOUTH : Direction.NORTH;
    }
}
*///?}
