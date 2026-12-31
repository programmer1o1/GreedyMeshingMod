package hi.sierra.greedy_meshing.client.sodium;

// Sodium 0.9.4 (26.4) dropped ChunkModelBuilder.asFallbackVertexConsumer, which the greedy emitter used.
//? if >=26.4 {
/*import hi.sierra.greedy_meshing.client.GreedyQuadCollector;
import net.caffeinemc.mods.sodium.api.util.ColorARGB;
import net.caffeinemc.mods.sodium.api.util.NormI8;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public final class GreedySodiumQuadConsumer extends GreedyQuadCollector {
    private final ChunkVertexEncoder.Vertex[] vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();
    private final ChunkModelBuilder builder;
    private final Material material;
    private final TranslucentGeometryCollector collector;

    public GreedySodiumQuadConsumer(ChunkModelBuilder builder, Material material, TranslucentGeometryCollector collector) {
        this.builder = builder;
        this.material = material;
        this.collector = collector;
    }

    // Sodium only animates the sprites a section reports as visible.
    public GreedySodiumQuadConsumer sprite(TextureAtlasSprite sprite) {
        builder.addSprite(sprite);
        return this;
    }

    @Override
    protected void emitQuad() {
        for (int i = 0; i < 4; i++) {
            ChunkVertexEncoder.Vertex vertex = vertices[i];
            vertex.x = x[i];
            vertex.y = y[i];
            vertex.z = z[i];
            vertex.u = u[i];
            vertex.v = v[i];
            vertex.light = light[i];
            vertex.color = ColorARGB.toABGR(color[i]);
            vertex.ao = 1.0f;
        }
        int normal = NormI8.pack(normalX, normalY, normalZ);
        ModelQuadFacing facing = ModelQuadFacing.fromPackedNormal(normal);
        if (material.isTranslucent() && collector != null && collector.appendQuad(vertices, facing, normal)) {
            return;
        }
        builder.getVertexBuffer(facing).push(vertices, material);
    }
}
*///?}
