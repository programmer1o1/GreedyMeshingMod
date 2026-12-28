package hi.sierra.greedy_meshing.client;

//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
*///?} else {
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.renderer.block.model.BakedQuad;
//? if >=1.21.5 {
/*import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
*///?} else {
import net.minecraft.client.resources.model.BakedModel;
//?}
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared generation-stamped cache of per-(BlockState, Direction) face appearance layers across
 * Sodium, vanilla and VulkanMod. Pre-resolves each layer's emissive companion sprite and merged-shader
 * compatibility once per model reload so chunk-build threads never walk baked models or query
 * {@code ResourceManager} per emitted quad.
 */
public final class GreedyFaceLayerCache {
    private static final ConcurrentHashMap<BlockState, List<FaceAppearance>[]> CACHE =
            new ConcurrentHashMap<>();
    private static volatile int cachedGeneration = -1;

    private GreedyFaceLayerCache() {
    }

    @SuppressWarnings("unchecked")
    public static List<FaceAppearance> resolve(BlockState state, Direction face) {
        int generation = GreedySpriteSupport.generation();
        if (generation != cachedGeneration) {
            CACHE.clear();
            cachedGeneration = generation;
        }
        List<FaceAppearance>[] perFace = CACHE.get(state);
        if (perFace == null) {
            perFace = new List[6];
            List<FaceAppearance>[] existing = CACHE.putIfAbsent(state, perFace);
            if (existing != null) {
                perFace = existing;
            }
        }
        int fi = face.ordinal();
        List<FaceAppearance> cached = perFace[fi];
        if (cached == null) {
            cached = List.copyOf(resolveUncached(state, face));
            if (generation == GreedySpriteSupport.generation()) {
                perFace[fi] = cached;
            }
        }
        return cached;
    }

    private static List<FaceAppearance> resolveUncached(BlockState state, Direction face) {
        if (state.is(Blocks.WATER)) {
            return resolveWaterFaceLayers(state);
        }
        //? if UNOBFUSCATED {
        /*BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        RandomSource random = RandomSource.create(0L);
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(random, parts);
        List<FaceAppearance> layers = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            for (BakedQuad quad : part.getQuads(face)) {
                layers.add(makeAppearance(
                        quad.materialInfo().sprite(),
                        quad.materialInfo().isTinted(),
                        quad.materialInfo().layer(),
                        quad.materialInfo().tintIndex()
                ));
            }
        }
        for (BlockStateModelPart part : parts) {
            for (BakedQuad quad : part.getQuads(null)) {
                if (quad.direction() == face) {
                    layers.add(makeAppearance(
                            quad.materialInfo().sprite(),
                            quad.materialInfo().isTinted(),
                            quad.materialInfo().layer(),
                            quad.materialInfo().tintIndex()
                    ));
                }
            }
        }
        if (layers.isEmpty()) {
            layers.add(makeAppearance(model.particleMaterial().sprite(), false, ChunkSectionLayer.SOLID, -1));
        }
        *///?} else if >=1.21.5 {
        /*BlockStateModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        RandomSource random = RandomSource.create(0L);
        List<BlockModelPart> parts = model.collectParts(random);
        List<FaceAppearance> layers = new ArrayList<>();
        for (BlockModelPart part : parts) {
            for (BakedQuad quad : part.getQuads(face)) {
                layers.add(makeAppearance(quad.sprite(), quad.isTinted(), quad.tintIndex()));
            }
        }
        for (BlockModelPart part : parts) {
            for (BakedQuad quad : part.getQuads(null)) {
                if (quad.direction() == face) {
                    layers.add(makeAppearance(quad.sprite(), quad.isTinted(), quad.tintIndex()));
                }
            }
        }
        if (layers.isEmpty()) {
            layers.add(makeAppearance(model.particleIcon(), false, -1));
        }
        *///?} else {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        RandomSource random = RandomSource.create(0L);
        List<FaceAppearance> layers = new ArrayList<>();
        for (BakedQuad quad : model.getQuads(state, face, random)) {
            layers.add(makeAppearance(quad.getSprite(), quad.isTinted(), quad.getTintIndex()));
        }
        for (BakedQuad quad : model.getQuads(state, null, random)) {
            if (quad.getDirection() == face) {
                layers.add(makeAppearance(quad.getSprite(), quad.isTinted(), quad.getTintIndex()));
            }
        }
        if (layers.isEmpty()) {
            layers.add(makeAppearance(model.getParticleIcon(), false, -1));
        }
        //?}
        return layers;
    }

    private static List<FaceAppearance> resolveWaterFaceLayers(BlockState state) {
        //? if UNOBFUSCATED {
        /*return List.of();
        *///?} else {
        FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(Fluids.WATER);
        if (handler == null) {
            return List.of();
        }
        TextureAtlasSprite sprite = handler.getFluidSprites(null, null, state.getFluidState())[0];
        return List.of(makeAppearance(sprite, true, -1));
        //?}
    }

    //? if UNOBFUSCATED {
    /*private static FaceAppearance makeAppearance(
            TextureAtlasSprite sprite, boolean tinted, ChunkSectionLayer layer, int tintIndex
    ) {
        TextureAtlasSprite emissive = GreedyEmissiveSupport.find(sprite);
        int spriteWidth = sprite.contents().width();
        boolean mergedOk = GreedySpriteSupport.supportsMergedShaderSprite(sprite);
        boolean emissiveMergedOk = emissive != null && GreedySpriteSupport.supportsMergedShaderSprite(emissive);
        return new FaceAppearance(sprite, tinted, layer, tintIndex, spriteWidth, mergedOk, emissive, emissiveMergedOk);
    }

    public record FaceAppearance(
            TextureAtlasSprite sprite,
            boolean tinted,
            ChunkSectionLayer layer,
            int tintIndex,
            int spriteWidth,
            boolean supportsMergedShader,
            TextureAtlasSprite emissive,
            boolean emissiveSupportsMergedShader
    ) {
    }
    *///?} else {
    private static FaceAppearance makeAppearance(
            TextureAtlasSprite sprite, boolean tinted, int tintIndex
    ) {
        TextureAtlasSprite emissive = GreedyEmissiveSupport.find(sprite);
        int spriteWidth = sprite.contents().width();
        boolean mergedOk = GreedySpriteSupport.supportsMergedShaderSprite(sprite);
        boolean emissiveMergedOk = emissive != null && GreedySpriteSupport.supportsMergedShaderSprite(emissive);
        return new FaceAppearance(sprite, tinted, tintIndex, spriteWidth, mergedOk, emissive, emissiveMergedOk);
    }

    public record FaceAppearance(
            TextureAtlasSprite sprite,
            boolean tinted,
            int tintIndex,
            int spriteWidth,
            boolean supportsMergedShader,
            TextureAtlasSprite emissive,
            boolean emissiveSupportsMergedShader
    ) {
    }
    //?}
}
