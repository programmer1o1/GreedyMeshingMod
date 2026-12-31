package hi.sierra.greedy_meshing.mixin.client;

//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PulledFormats;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import hi.sierra.greedy_meshing.client.GreedyTerrainBuffer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

// Vanilla's 32-byte face entry holds one colour per face. Greedy quads need one per corner (a merged
// face can span a biome blend), so they use the entry like this; core/terrain.vsh reads it back:
//   0  position (3 bytes), then the marker in the top byte, which vanilla always writes as 0
//   4  corner 0 colour    8  corner 1 colour    (vanilla: face colour, then corner brightness)
//   12 light              20 shape index        (both as vanilla)
//   24 corner 2 colour    28 corner 3 colour    (unused by vanilla)
@Mixin(SectionBufferBuilder.class)
public abstract class SectionBufferBuilderMixin implements GreedyTerrainBuffer {
    @Shadow @Final private ByteBufferBuilder buffer;
    @Shadow @Final private ChunkSectionLayer layer;
    @Shadow private int vertices;

    @Shadow
    private void ensureBuilding() {
        throw new AssertionError();
    }

    @Shadow
    private int getOrRegisterBakedQuad(BakedQuad quad) {
        throw new AssertionError();
    }

    @Override
    public void greedyMeshing$addQuad(BakedQuad shape, int x, int y, int z, int[] argb, int[] light) {
        ensureBuilding();
        if (vertices >= 16777215) {
            throw new IllegalStateException("Too many vertices in one chunk section layer");
        }
        vertices += 4;
        int shapeIndex = getOrRegisterBakedQuad(shape);

        long lightPacked = 0L;
        for (int corner = 0; corner < 4; corner++) {
            long rg8 = (light[corner] & 0xFF) | (light[corner] >>> 8 & 0xFF00);
            lightPacked |= rg8 << (16 * corner);
        }

        long pointer = buffer.reserve(layer.vertexBufferFaceSize());
        MemoryUtil.memPutInt(pointer + PulledFormats.TERRAIN_FACE_POSITION_OFFSET, argb[0] & 0xFF000000
                | SectionBufferBuilder.packPositionChannel(z) << 16
                | SectionBufferBuilder.packPositionChannel(y) << 8
                | SectionBufferBuilder.packPositionChannel(x));
        MemoryUtil.memPutInt(pointer + 4L, ARGB.toABGR(argb[0]));
        MemoryUtil.memPutInt(pointer + 8L, ARGB.toABGR(argb[1]));
        MemoryUtil.memPutLong(pointer + PulledFormats.TERRAIN_FACE_LIGHTING_OFFSET, lightPacked);
        MemoryUtil.memPutInt(pointer + PulledFormats.TERRAIN_FACE_BAKED_QUAD_INDEX_OFFSET, shapeIndex);
        MemoryUtil.memPutInt(pointer + 24L, ARGB.toABGR(argb[2]));
        MemoryUtil.memPutInt(pointer + 28L, ARGB.toABGR(argb[3]));
    }
}
*///?} else {
import net.minecraft.client.renderer.chunk.SectionCompiler;
import org.spongepowered.asm.mixin.Mixin;

// Stub for versions without SectionBufferBuilder (added in 26.4)
@Mixin(SectionCompiler.class)
public abstract class SectionBufferBuilderMixin {
}
//?}
