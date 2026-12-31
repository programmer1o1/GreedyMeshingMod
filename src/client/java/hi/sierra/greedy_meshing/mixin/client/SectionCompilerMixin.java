package hi.sierra.greedy_meshing.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.SectionBufferBuilder;
*///?}
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
*///?} else if >=1.21.5 {
/*import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
*///?} else {
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
//?}
// Greedy Water is not yet supported on the UNOBFUSCATED (26.x) branch (see
// GreedyEligibility.isGreedyWaterSource) — BlockRenderDispatcher's package and the fabric-api
// fluid-rendering module's jar-in-jar resolution both differ there and haven't been verified.
//? if UNOBFUSCATED {

//?} else {
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
//?}
import net.minecraft.client.renderer.SectionBufferBuilderPack;
//? if >=1.21.6 {
/*import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
*///?} else {
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
//?}
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.BlockAndTintGetter;
*///?} else {
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import hi.sierra.greedy_meshing.GreedyConfig;
import hi.sierra.greedy_meshing.GreedyEligibility;
import hi.sierra.greedy_meshing.GreedyMesher;
import hi.sierra.greedy_meshing.client.GreedyDebugStore;
import hi.sierra.greedy_meshing.client.GreedyFaceLayerCache;
import hi.sierra.greedy_meshing.client.GreedyFaceVisibility;
import hi.sierra.greedy_meshing.client.GreedyLighting;
import hi.sierra.greedy_meshing.client.GreedyPerformanceStats;
import hi.sierra.greedy_meshing.client.GreedyRuntimeState;
import hi.sierra.greedy_meshing.client.GreedySectionCache;
import hi.sierra.greedy_meshing.client.GreedySpriteSupport;
import hi.sierra.greedy_meshing.client.GreedyVanillaWorkState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
    //? if >=26.4 {
    /*@Shadow
    protected abstract SectionBufferBuilder getOrBeginLayer(
            Map<ChunkSectionLayer, SectionBufferBuilder> map,
            SectionBufferBuilderPack pack,
            ChunkSectionLayer layer
    );
    *///?} else if >=1.21.6 {
    /*@Shadow
    protected abstract BufferBuilder getOrBeginLayer(
            Map<ChunkSectionLayer, BufferBuilder> map,
            SectionBufferBuilderPack pack,
            ChunkSectionLayer layer
    );
    *///?} else {
    @Shadow
    protected abstract BufferBuilder getOrBeginLayer(
            Map<RenderType, BufferBuilder> map,
            SectionBufferBuilderPack pack,
            RenderType layer
    );
    //?}

    @Unique
    private static final ThreadLocal<GreedyVanillaWorkState> GREEDY_MESHING$STATE = ThreadLocal.withInitial(GreedyVanillaWorkState::new);
    @Inject(method = "compile", at = @At("HEAD"))
    private void greedyMeshing$beginCompile(
            SectionPos sectionPos,
            //? if >=1.21.6 {
            /*RenderSectionRegion renderSectionRegion,
            *///?} else {
            RenderChunkRegion renderSectionRegion,
            //?}
            VertexSorting vertexSorting,
            SectionBufferBuilderPack sectionBufferBuilderPack,
            CallbackInfoReturnable<SectionCompiler.Results> cir
    ) {
        GreedyVanillaWorkState work = GREEDY_MESHING$STATE.get();
        work.reset(sectionPos);
        GreedyDebugStore.clearSection(sectionPos.asLong());
        // Zero the section's live contribution up front so a rebuild that merges nothing leaves no
        // stale geometry behind in the loaded-terrain totals.
        GreedyPerformanceStats.clearSectionGeometry(sectionPos.asLong());
        GreedyPerformanceStats.onVanillaCompileHook();
    }

    /**
     * Wraps getRenderShape() inside the block iteration loop of compile().
     * This works WITH Fabric Indigo's redirect — if Indigo is present, our wrapper
     * runs around Indigo's redirect. For greedy-eligible blocks, we store them and
     * return INVISIBLE to prevent both Indigo and vanilla from rendering them.
     */
    @WrapOperation(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"
            )
    )
    private RenderShape greedyMeshing$wrapGetRenderShape(
            BlockState state,
            Operation<RenderShape> original,
            //? if >=1.21.6 {
            /*@Local(argsOnly = true) RenderSectionRegion region,
            *///?} else {
            @Local(argsOnly = true) RenderChunkRegion region,
            //?}
            @Local(ordinal = 2) BlockPos blockPos
    ) {
        GreedyVanillaWorkState work = GREEDY_MESHING$STATE.get();
        if (work.initialized() && work.greedyActive()) {
            int localX = blockPos.getX() - work.baseX();
            int localY = blockPos.getY() - work.baseY();
            int localZ = blockPos.getZ() - work.baseZ();
            if (localX >= 0 && localX < GreedyMesher.SECTION_SIZE
                    && localY >= 0 && localY < GreedyMesher.SECTION_SIZE
                    && localZ >= 0 && localZ < GreedyMesher.SECTION_SIZE
                    && greedyMeshing$isEligible(work, state, region, blockPos)) {
                int idx = GreedyMesher.index(localX, localY, localZ);
                work.addEligible(idx, state);
                return RenderShape.INVISIBLE;
            }
        }
        return original.call(state);
    }

    @Unique
    private static boolean greedyMeshing$isEligible(
            GreedyVanillaWorkState work, BlockState state, BlockAndTintGetter region, BlockPos pos
    ) {
        if (work.hasVerdictFor(state)) {
            return work.lastVerdictFor(state);
        }
        boolean verdict = GreedyEligibility.isGreedyOpaqueCube(state, region, pos)
                && GreedySpriteSupport.supportsGreedySpriteSizes(state);
        work.rememberVerdict(state, verdict);
        return verdict;
    }

    // Water's fluid quads are emitted through a code path entirely separate from the block-model
    // loop above — BlockState.getRenderShape() for water is INVISIBLE, so
    // greedyMeshing$wrapGetRenderShape never sees it. This redirects the fluid-render call itself.
    // Only plain still-water source blocks that pass GreedyEligibility.isGreedyWaterSource are
    // captured; everything else (flowing water, waterlogged blocks, lava, modded fluids) falls
    // through to vanilla's normal per-block rendering. Not yet wired up on the UNOBFUSCATED (26.x)
    // branch — see the import guard above and GreedyEligibility.isGreedyWaterSource, which always
    // returns false there, making this omission a no-op rather than a behavior change.
    //? if UNOBFUSCATED {
    
    //?} else {
    @Redirect(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderLiquid(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"
            )
    )
    private void greedyMeshing$redirectRenderLiquid(
            BlockRenderDispatcher dispatcher,
            BlockPos pos,
            BlockAndTintGetter level,
            VertexConsumer output,
            BlockState state,
            FluidState fluidState
    ) {
        GreedyVanillaWorkState work = GREEDY_MESHING$STATE.get();
        if (work.initialized() && work.greedyActive()
                && GreedyEligibility.isGreedyWaterSource(state, level, pos)) {
            int localX = pos.getX() - work.baseX();
            int localY = pos.getY() - work.baseY();
            int localZ = pos.getZ() - work.baseZ();
            if (localX >= 0 && localX < GreedyMesher.SECTION_SIZE
                    && localY >= 0 && localY < GreedyMesher.SECTION_SIZE
                    && localZ >= 0 && localZ < GreedyMesher.SECTION_SIZE) {
                work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
                return;
            }
        }
        dispatcher.renderLiquid(pos, level, output, state, fluidState);
    }
    //?}

    /**
     * Inject just before the map.entrySet() loop that builds MeshData from BufferBuilders.
     * At this point, Indigo/vanilla have rendered all non-greedy blocks into the buffers.
     * We add our greedy quads to the SOLID buffer before it gets built into MeshData.
     */
    @Inject(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;entrySet()Ljava/util/Set;"
            )
    )
    private void greedyMeshing$emitGreedyQuads(
            SectionPos sectionPos,
            //? if >=1.21.6 {
            /*RenderSectionRegion renderSectionRegion,
            *///?} else {
            RenderChunkRegion renderSectionRegion,
            //?}
            VertexSorting vertexSorting,
            SectionBufferBuilderPack sectionBufferBuilderPack,
            CallbackInfoReturnable<SectionCompiler.Results> cir,
            //? if >=26.4 {
            /*@Local Map<ChunkSectionLayer, SectionBufferBuilder> map
            *///?} else if >=1.21.6 {
            /*@Local Map<ChunkSectionLayer, BufferBuilder> map
            *///?} else {
            @Local Map<RenderType, BufferBuilder> map
            //?}
    ) {
        GreedyVanillaWorkState work = GREEDY_MESHING$STATE.get();
        try {
            if (!work.greedyActive() || work.eligibleCount() <= 0) {
                return;
            }

            int baseX = work.baseX();
            int baseY = work.baseY();
            int baseZ = work.baseZ();
            long greedyBuildStartNanos = System.nanoTime();
            work.scratchLighting.applyDirectionalShade =
                    !GreedyRuntimeState.isInSableSubLevel(baseX >> 4, baseZ >> 4)
                    && !GreedyRuntimeState.isFlatLighting();

            int[][] mergeKeys = work.faceMergeKeys();
            GreedySectionCache sectionCache = GreedySectionCache.forThread();
            sectionCache.begin(renderSectionRegion, baseX, baseY, baseZ);
            work.scratchLighting.cache = sectionCache;
            GreedyFaceVisibility.populate(renderSectionRegion, sectionCache, work.sectionStates(), work.visibleFaces(), mergeKeys, baseX, baseY, baseZ, work.eligibleIndices(), work.eligibleCount());
            List<GreedyMesher.GreedyQuad> merged = GreedyMesher.meshWithKeys(
                    work.sectionStates(), work.visibleFaces(), mergeKeys
            );
            if (merged.isEmpty()) {
                return;
            }

            boolean captureDebug = GreedyConfig.debugWireframe() || GreedyConfig.debugTrianglesHud() || GreedyConfig.debugComparison();
            List<GreedyDebugStore.DebugQuad> debugQuads = captureDebug ? new ArrayList<>(merged.size()) : List.of();
            int emittedQuads = 0;
            int vanillaEquivalent = 0;
            boolean shaderPackActive = GreedyRuntimeState.isShaderPackActive();

            for (GreedyMesher.GreedyQuad quad : merged) {
                List<GreedyFaceLayerCache.FaceAppearance> faceLayers = GreedyFaceLayerCache.resolve(quad.state(), quad.face());
                int blockFaces = quad.width() * quad.height();
                float top = GreedyLighting.waterSurfaceTop(renderSectionRegion, sectionCache, quad.state(),
                        baseX + quad.x(), baseY + quad.y(), baseZ + quad.z(), work.scratchTintPos);
                for (GreedyFaceLayerCache.FaceAppearance faceLayer : faceLayers) {
                    //? if >=26.4 {
                    /*VertexConsumer layerBuilder = work.quadConsumer.target(
                            getOrBeginLayer(map, sectionBufferBuilderPack, faceLayer.layer()));
                    *///?} else if UNOBFUSCATED {
                    /*BufferBuilder layerBuilder = getOrBeginLayer(map, sectionBufferBuilderPack, faceLayer.layer());
                    *///?} else {
                    BufferBuilder layerBuilder = getOrBeginLayer(map, sectionBufferBuilderPack,
                            quad.state().is(Blocks.WATER)
                                    ? ItemBlockRenderTypes.getRenderLayer(quad.state().getFluidState())
                                    : ItemBlockRenderTypes.getChunkRenderType(quad.state()));
                    //?}
                    if (shaderPackActive || !faceLayer.supportsMergedShader()) {
                        emittedQuads += emitTiledQuads(layerBuilder, quad, top,
                                faceLayer.sprite().getU0(), faceLayer.sprite().getU1(),
                                faceLayer.sprite().getV0(), faceLayer.sprite().getV1(),
                                faceLayer.tinted(), faceLayer.tintIndex(), renderSectionRegion, baseX, baseY, baseZ,
                                work, false);
                    } else {
                        emittedQuads += emitGreedyQuad(layerBuilder, quad, top,
                                faceLayer.sprite().getU0(), faceLayer.sprite().getU1(),
                                faceLayer.sprite().getV0(), faceLayer.sprite().getV1(),
                                faceLayer.tinted(), faceLayer.tintIndex(), renderSectionRegion, baseX, baseY, baseZ,
                                work, faceLayer.spriteWidth(), work.visibleFaces()[quad.face().ordinal()]);
                    }
                    TextureAtlasSprite emissive = faceLayer.emissive();
                    if (emissive != null) {
                        //? if >=26.4 {
                        /*VertexConsumer emissiveBuilder = work.quadConsumer.target(
                                getOrBeginLayer(map, sectionBufferBuilderPack, ChunkSectionLayer.CUTOUT));
                        *///?} else if >=1.21.6 {
                        /*BufferBuilder emissiveBuilder = getOrBeginLayer(map, sectionBufferBuilderPack, ChunkSectionLayer.CUTOUT);
                        *///?} else {
                        BufferBuilder emissiveBuilder = getOrBeginLayer(map, sectionBufferBuilderPack, RenderType.cutout());
                        //?}
                        if (!shaderPackActive && faceLayer.emissiveSupportsMergedShader()) {
                            emittedQuads += emitMergedEmissiveQuad(emissiveBuilder, quad, top,
                                    emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                    emissive.contents().width(), work);
                        } else {
                            emittedQuads += emitTiledQuads(emissiveBuilder, quad, top,
                                    emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                    false, -1, renderSectionRegion, baseX, baseY, baseZ, work, true);
                        }
                    }
                    vanillaEquivalent += blockFaces;
                }
                if (captureDebug) {
                    debugQuads.add(toDebugQuad(quad, top, baseX, baseY, baseZ));
                }
            }

            GreedyPerformanceStats.onGreedySectionBuilt(work.eligibleCount(), merged.size(), emittedQuads, vanillaEquivalent);
            GreedyPerformanceStats.recordBuildNanos(System.nanoTime() - greedyBuildStartNanos);
            GreedyPerformanceStats.setSectionGeometry(sectionPos.asLong(), emittedQuads, vanillaEquivalent);
            if (captureDebug) {
                GreedyDebugStore.setSectionQuads(sectionPos.asLong(), debugQuads);
            }
        } finally {
            GreedySectionCache.forThread().end();
            work.release();
        }
    }

    private static GreedyDebugStore.DebugQuad toDebugQuad(
            GreedyMesher.GreedyQuad quad, float top, int baseX, int baseY, int baseZ
    ) {
        float[] c = corners(quad, top);
        return new GreedyDebugStore.DebugQuad(
                c[0] + baseX, c[1] + baseY, c[2] + baseZ,
                c[3] + baseX, c[4] + baseY, c[5] + baseZ,
                c[6] + baseX, c[7] + baseY, c[8] + baseZ,
                c[9] + baseX, c[10] + baseY, c[11] + baseZ
        );
    }

    /** Max sub-quad size for lighting subdivision. Larger merged quads are split into
     *  sub-quads of at most this size so lighting gets sampled every LIGHT_STEP blocks. */
    private static final int LIGHT_STEP = 4;

    private static int emitGreedyQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            //? if >=1.21.6 {
            /*boolean applyTint, int tintIndex, RenderSectionRegion region,
            *///?} else {
            boolean applyTint, int tintIndex, RenderChunkRegion region,
            //?}
            int baseX, int baseY, int baseZ,
            GreedyVanillaWorkState work,
            int spriteSize,
            BitSet visible
    ) {
        int W = quad.width();
        int H = quad.height();

        // Single-block: emit directly with full AO
        if (W == 1 && H == 1) {
            emitSubQuad(consumer, quad, top, 0, 0, 1, 1, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, region, baseX, baseY, baseZ, work, true, spriteSize, 0);
            return 1;
        }

        int skirtMask = greedyMeshing$computeSkirtMask(visible, quad.face(), quad.x(), quad.y(), quad.z(), W, H);
        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        if (GreedyLighting.isUniformQuad(region, quad, baseX, baseY, baseZ, LIGHT_STEP,
                applyTint, tintIndex, blockColors, work.scratchTintPos, work.scratchLighting)) {
            emitSubQuad(consumer, quad, top, 0, 0, W, H, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, region, baseX, baseY, baseZ, work, false, spriteSize, skirtMask);
            return 1;
        }

        // Subdivide into LIGHT_STEP x LIGHT_STEP sub-quads for better lighting
        int count = 0;
        for (int sv = 0; sv < H; sv += LIGHT_STEP) {
            int sh = Math.min(LIGHT_STEP, H - sv);
            for (int su = 0; su < W; su += LIGHT_STEP) {
                int sw = Math.min(LIGHT_STEP, W - su);
                emitSubQuad(consumer, quad, top, su, sv, sw, sh, W, H, u0, u1, v0, v1,
                        applyTint, tintIndex, region, baseX, baseY, baseZ, work, false, spriteSize, skirtMask);
                count++;
            }
        }
        return count;
    }

    @Unique
    private static int emitMergedEmissiveQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            int spriteSize, GreedyVanillaWorkState work
    ) {
        Direction face = quad.face();
        float[] c = work.scratchCorners;
        fillCorners(c, face, quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), top);
        float nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
        float ox = nx * 0.05f, oy = ny * 0.05f, oz = nz * 0.05f;
        float cu = (u0 + u1) * 0.5f, cv = (v0 + v1) * 0.5f;
        int packedColor = ((int) (GreedySpriteSupport.mergedFaceAlpha(face, spriteSize) * 255.0f) << 24) | 0x00FFFFFF;
        for (int vi = 0; vi < 4; vi++) {
            int ci = vi * 3;
            consumer.addVertex(c[ci] + ox, c[ci + 1] + oy, c[ci + 2] + oz, packedColor, cu, cv, 0, 0xF000F0, nx, ny, nz);
        }
        return 1;
    }

    /**
     * Bitmask (1=uMin, 2=uMax, 4=vMin, 8=vMax) of which outer edges of a merged quad are safe to
     * crack-skirt: either the true edge of the 16-block section (the original cross-section T-junction
     * case this fix targets), or an edge that actually borders more visible same-direction geometry
     * (a real seam between two separately-meshed quads). An edge with neither is a genuine silhouette
     * — e.g. a block corner where a perpendicular face meets — and nudging it outward there pushes the
     * quad past the true geometric boundary into that other face's space instead of closing a gap.
     */
    @Unique
    private static int greedyMeshing$computeSkirtMask(BitSet visible, Direction face, int qx, int qy, int qz, int w, int h) {
        int uStart, vStart;
        switch (face) {
            case NORTH, SOUTH -> { uStart = qx; vStart = qy; }
            case WEST, EAST   -> { uStart = qz; vStart = qy; }
            default           -> { uStart = qx; vStart = qz; } // DOWN, UP
        }
        int mask = 0;
        if (uStart == 0 || greedyMeshing$edgeHasNeighbor(visible, face, qx, qy, qz, w, h, -1, 0)) mask |= 1;
        if (uStart + w == GreedyMesher.SECTION_SIZE || greedyMeshing$edgeHasNeighbor(visible, face, qx, qy, qz, w, h, 1, 0)) mask |= 2;
        if (vStart == 0 || greedyMeshing$edgeHasNeighbor(visible, face, qx, qy, qz, w, h, 0, -1)) mask |= 4;
        if (vStart + h == GreedyMesher.SECTION_SIZE || greedyMeshing$edgeHasNeighbor(visible, face, qx, qy, qz, w, h, 0, 1)) mask |= 8;
        return mask;
    }

    @Unique
    private static boolean greedyMeshing$edgeHasNeighbor(BitSet visible, Direction face, int qx, int qy, int qz, int w, int h, int du, int dv) {
        if (du != 0) {
            int u = du < 0 ? -1 : w;
            for (int v = 0; v < h; v++) {
                if (greedyMeshing$cellVisible(visible, face, qx, qy, qz, u, v)) return true;
            }
        } else {
            int v = dv < 0 ? -1 : h;
            for (int u = 0; u < w; u++) {
                if (greedyMeshing$cellVisible(visible, face, qx, qy, qz, u, v)) return true;
            }
        }
        return false;
    }

    @Unique
    private static boolean greedyMeshing$cellVisible(BitSet visible, Direction face, int qx, int qy, int qz, int u, int v) {
        int x, y, z;
        switch (face) {
            case NORTH, SOUTH -> { x = qx + u; y = qy + v; z = qz; }
            case WEST, EAST   -> { x = qx; y = qy + v; z = qz + u; }
            default           -> { x = qx + u; y = qy; z = qz + v; } // DOWN, UP
        }
        if (x < 0 || x >= GreedyMesher.SECTION_SIZE || y < 0 || y >= GreedyMesher.SECTION_SIZE || z < 0 || z >= GreedyMesher.SECTION_SIZE) {
            return false;
        }
        return visible.get(GreedyMesher.index(x, y, z));
    }

    /** World-space overlap nudged onto a merged quad's outer edge to hide sub-pixel raster
     *  gaps ("T-junction cracks") some GPU drivers leave between it and neighboring quads that
     *  were meshed independently. Small enough to be visually imperceptible. */
    @Unique
    private static final float CRACK_SKIRT = 1f / 128f;

    @Unique
    private static void emitSubQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            int offU, int offV, int subW, int subH, int fullW, int fullH,
            float u0, float u1, float v0, float v1,
            //? if >=1.21.6 {
            /*boolean applyTint, int tintIndex, RenderSectionRegion region,
            *///?} else {
            boolean applyTint, int tintIndex, RenderChunkRegion region,
            //?}
            int baseX, int baseY, int baseZ,
            GreedyVanillaWorkState work,
            boolean fullAO,
            int spriteSize,
            int skirtMask
    ) {
        Direction face = quad.face();
        int qx = quad.x(), qy = quad.y(), qz = quad.z();

        int sx, sy, sz;
        switch (face) {
            case NORTH, SOUTH -> { sx = qx + offU; sy = qy + offV; sz = qz; }
            case WEST, EAST   -> { sx = qx; sy = qy + offV; sz = qz + offU; }
            case DOWN, UP     -> { sx = qx + offU; sy = qy; sz = qz + offV; }
            default -> { sx = qx; sy = qy; sz = qz; }
        }

        float[] c = work.scratchCorners;
        fillCorners(c, face, sx, sy, sz, subW, subH, top);
        if (!fullAO && GreedyRuntimeState.requiresCrackSafeSubdivision()) {
            skirtCorners(c, face,
                    offU == 0 && (skirtMask & 1) != 0,
                    offU + subW == fullW && (skirtMask & 2) != 0,
                    offV == 0 && (skirtMask & 4) != 0,
                    offV + subH == fullH && (skirtMask & 8) != 0);
        }
        float faceAlpha = GreedySpriteSupport.mergedFaceAlpha(face, spriteSize);
        float nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();

        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        BlockPos.MutableBlockPos tintPos = work.scratchTintPos;
        GreedyLighting.Scratch lighting = work.scratchLighting;

        float[] brightness = work.scratchBrightness;
        int[] lightmap = work.scratchLightmap;
        float[] tintR = work.scratchTintR;
        float[] tintG = work.scratchTintG;
        float[] tintB = work.scratchTintB;

        int[][] cornerBlocks = work.scratchCornerBlocks;
        greedyMeshing$fillCornerBlockPositions(cornerBlocks, face, sx, sy, sz, subW, subH, baseX, baseY, baseZ);

        GreedyLighting.computeSubQuadLightingAndTint(
                region, quad.state(), face, subW, subH, cornerBlocks,
                applyTint, tintIndex, blockColors, tintPos, lighting,
                brightness, lightmap, tintR, tintG, tintB
        );

        float cu = (u0 + u1) * 0.5f;
        float cv = (v0 + v1) * 0.5f;

        int a = (int) (faceAlpha * 255.0f) << 24;
        for (int vi = 0; vi < 4; vi++) {
            int ci = vi * 3;
            float br = brightness[vi];
            int packedColor = a
                    | ((int) (br * tintR[vi] * 255.0f) << 16)
                    | ((int) (br * tintG[vi] * 255.0f) << 8)
                    | (int) (br * tintB[vi] * 255.0f);
            consumer.addVertex(c[ci], c[ci + 1], c[ci + 2], packedColor, cu, cv, 0, lightmap[vi], nx, ny, nz);
        }
    }

    /**
     * Shader-pack fallback: emits one quad per block tile within the merged area.
     * Each tile gets correct per-block UVs and lighting, so external shaders
     * render them properly without needing custom UV tiling logic.
     * Still benefits from face culling (hidden internal faces already removed).
     */
    @Unique
    private static int emitTiledQuads(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            //? if >=1.21.6 {
            /*boolean applyTint, int tintIndex, RenderSectionRegion region,
            *///?} else {
            boolean applyTint, int tintIndex, RenderChunkRegion region,
            //?}
            int baseX, int baseY, int baseZ,
            GreedyVanillaWorkState work,
            boolean fullbright
    ) {
        float nx = quad.face().getStepX(), ny = quad.face().getStepY(), nz = quad.face().getStepZ();
        boolean flipV = quad.face().getAxis().isHorizontal();
        float tv0 = flipV ? v1 : v0, tv1 = flipV ? v0 : v1;

        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        BlockPos.MutableBlockPos tintPos = work.scratchTintPos;
        GreedyLighting.Scratch lighting = work.scratchLighting;

        int W = quad.width();
        int H = quad.height();
        float[] c = work.scratchCorners;
        fillCorners(c, quad.face(), quad.x(), quad.y(), quad.z(), W, H, top);
        int count = 0;

        for (int tv = 0; tv < H; tv++) {
            for (int tu = 0; tu < W; tu++) {
                float fu0 = (float) tu / W, fu1 = (float) (tu + 1) / W;
                float fv0 = (float) tv / H, fv1 = (float) (tv + 1) / H;

                float x00 = greedyMeshing$interpolate(c, fu0, fv0, 0), y00 = greedyMeshing$interpolate(c, fu0, fv0, 1), z00 = greedyMeshing$interpolate(c, fu0, fv0, 2);
                float x10 = greedyMeshing$interpolate(c, fu1, fv0, 0), y10 = greedyMeshing$interpolate(c, fu1, fv0, 1), z10 = greedyMeshing$interpolate(c, fu1, fv0, 2);
                float x11 = greedyMeshing$interpolate(c, fu1, fv1, 0), y11 = greedyMeshing$interpolate(c, fu1, fv1, 1), z11 = greedyMeshing$interpolate(c, fu1, fv1, 2);
                float x01 = greedyMeshing$interpolate(c, fu0, fv1, 0), y01 = greedyMeshing$interpolate(c, fu0, fv1, 1), z01 = greedyMeshing$interpolate(c, fu0, fv1, 2);

                int wx = baseX + (int) Math.floor(greedyMeshing$interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 0));
                int wy = baseY + (int) Math.floor(greedyMeshing$interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 1));
                int wz = baseZ + (int) Math.floor(greedyMeshing$interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 2));

                if (fullbright) {
                    java.util.Arrays.fill(lighting.brightness, 1.0f);
                    java.util.Arrays.fill(lighting.lightmap, 0xF000F0);
                } else {
                    GreedyLighting.computeTileLighting(region, quad.state(), quad.face(), wx, wy, wz, lighting);
                }

                int tint = applyTint ? GreedyLighting.tintColorForTile(quad.state(), region, wx, wy, wz, tintPos, blockColors, tintIndex) : 0xFFFFFF;
                float tintR = ((tint >> 16) & 0xFF) / 255.0f;
                float tintG = ((tint >> 8) & 0xFF) / 255.0f;
                float tintB = (tint & 0xFF) / 255.0f;

                for (int vi = 0; vi < 4; vi++) {
                    float br = lighting.brightness[vi];
                    int packedColor = 0xFF000000
                            | ((int) (br * tintR * 255.0f) << 16)
                            | ((int) (br * tintG * 255.0f) << 8)
                            | (int) (br * tintB * 255.0f);
                    float px, py, pz, pu, pv;
                    switch (vi) {
                        case 0 -> { px = x00; py = y00; pz = z00; pu = u0; pv = tv0; }
                        case 1 -> { px = x10; py = y10; pz = z10; pu = u1; pv = tv0; }
                        case 2 -> { px = x11; py = y11; pz = z11; pu = u1; pv = tv1; }
                        default -> { px = x01; py = y01; pz = z01; pu = u0; pv = tv1; }
                    }
                    if (fullbright) {
                        // A larger separation prevents the emissive companion from depth-fighting
                        // the base face when the ore is viewed at long distance.
                        px += nx * 0.05f;
                        py += ny * 0.05f;
                        pz += nz * 0.05f;
                    }
                    consumer.addVertex(px, py, pz, packedColor, pu, pv, 0, lighting.lightmap[vi], nx, ny, nz);
                }
                count++;
            }
        }
        return count;
    }

    @Unique
    private static float greedyMeshing$interpolate(float[] c, float fu, float fv, int axis) {
        float bottom = c[0 + axis] + (c[3 + axis] - c[0 + axis]) * fu;
        float top    = c[9 + axis] + (c[6 + axis] - c[9 + axis]) * fu;
        return bottom + (top - bottom) * fv;
    }

    @Unique
    private static void greedyMeshing$fillCornerBlockPositions(int[][] out, Direction face, int qx, int qy, int qz, int w, int h, int baseX, int baseY, int baseZ) {
        int x = baseX + qx;
        int y = baseY + qy;
        int z = baseZ + qz;
        switch (face) {
            case NORTH -> { out[0][0]=x+w-1; out[0][1]=y; out[0][2]=z; out[1][0]=x; out[1][1]=y; out[1][2]=z; out[2][0]=x; out[2][1]=y+h-1; out[2][2]=z; out[3][0]=x+w-1; out[3][1]=y+h-1; out[3][2]=z; }
            case SOUTH -> { out[0][0]=x; out[0][1]=y; out[0][2]=z; out[1][0]=x+w-1; out[1][1]=y; out[1][2]=z; out[2][0]=x+w-1; out[2][1]=y+h-1; out[2][2]=z; out[3][0]=x; out[3][1]=y+h-1; out[3][2]=z; }
            case WEST -> { out[0][0]=x; out[0][1]=y; out[0][2]=z; out[1][0]=x; out[1][1]=y; out[1][2]=z+w-1; out[2][0]=x; out[2][1]=y+h-1; out[2][2]=z+w-1; out[3][0]=x; out[3][1]=y+h-1; out[3][2]=z; }
            case EAST -> { out[0][0]=x; out[0][1]=y; out[0][2]=z+w-1; out[1][0]=x; out[1][1]=y; out[1][2]=z; out[2][0]=x; out[2][1]=y+h-1; out[2][2]=z; out[3][0]=x; out[3][1]=y+h-1; out[3][2]=z+w-1; }
            case DOWN -> { out[0][0]=x; out[0][1]=y; out[0][2]=z; out[1][0]=x+w-1; out[1][1]=y; out[1][2]=z; out[2][0]=x+w-1; out[2][1]=y; out[2][2]=z+h-1; out[3][0]=x; out[3][1]=y; out[3][2]=z+h-1; }
            case UP -> { out[0][0]=x; out[0][1]=y; out[0][2]=z+h-1; out[1][0]=x+w-1; out[1][1]=y; out[1][2]=z+h-1; out[2][0]=x+w-1; out[2][1]=y; out[2][2]=z; out[3][0]=x; out[3][1]=y; out[3][2]=z; }
        }
    }

    private static float[] corners(GreedyMesher.GreedyQuad quad, float top) {
        float[] out = new float[12];
        fillCorners(out, quad.face(), quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), top);
        return out;
    }

    private static void fillCorners(float[] out, Direction face, int qx, int qy, int qz, int w, int h, float top) {
        float x0 = qx, y0 = qy, z0 = qz;
        switch (face) {
            case NORTH -> { float x1 = x0 + w, y1 = y0 + h - 1 + top; out[0]=x1; out[1]=y0; out[2]=z0; out[3]=x0; out[4]=y0; out[5]=z0; out[6]=x0; out[7]=y1; out[8]=z0; out[9]=x1; out[10]=y1; out[11]=z0; }
            case SOUTH -> { float x1 = x0 + w, y1 = y0 + h - 1 + top, z1 = z0 + 1; out[0]=x0; out[1]=y0; out[2]=z1; out[3]=x1; out[4]=y0; out[5]=z1; out[6]=x1; out[7]=y1; out[8]=z1; out[9]=x0; out[10]=y1; out[11]=z1; }
            case WEST -> { float y1 = y0 + h - 1 + top, z1 = z0 + w; out[0]=x0; out[1]=y0; out[2]=z0; out[3]=x0; out[4]=y0; out[5]=z1; out[6]=x0; out[7]=y1; out[8]=z1; out[9]=x0; out[10]=y1; out[11]=z0; }
            case EAST -> { float x1 = x0 + 1, y1 = y0 + h - 1 + top, z1 = z0 + w; out[0]=x1; out[1]=y0; out[2]=z1; out[3]=x1; out[4]=y0; out[5]=z0; out[6]=x1; out[7]=y1; out[8]=z0; out[9]=x1; out[10]=y1; out[11]=z1; }
            case DOWN -> { float x1 = x0 + w, z1 = z0 + h; out[0]=x0; out[1]=y0; out[2]=z0; out[3]=x1; out[4]=y0; out[5]=z0; out[6]=x1; out[7]=y0; out[8]=z1; out[9]=x0; out[10]=y0; out[11]=z1; }
            case UP -> { float x1 = x0 + w, y1 = y0 + top, z1 = z0 + h; out[0]=x0; out[1]=y1; out[2]=z1; out[3]=x1; out[4]=y1; out[5]=z1; out[6]=x1; out[7]=y1; out[8]=z0; out[9]=x0; out[10]=y1; out[11]=z0; }
        }
    }

    // (uSide, vSide) per corner index, matching the fillCorners winding above: +1 means the
    // corner sits on that axis's max edge, -1 its min edge. Indexed by Direction.ordinal()
    // (DOWN, UP, NORTH, SOUTH, WEST, EAST).
    @Unique
    private static final int[][] CORNER_UV_SIDES = {
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // DOWN
            { -1,  1,  1,  1,  1, -1, -1, -1 }, // UP
            {  1, -1, -1, -1, -1,  1,  1,  1 }, // NORTH
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // SOUTH
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // WEST
            {  1, -1, -1, -1, -1,  1,  1,  1 }, // EAST
    };

    /** Nudges a merged quad's outer-boundary corners outward by {@link #CRACK_SKIRT} so it
     *  slightly overlaps neighboring quads meshed independently, hiding raster gaps at the
     *  shared edge without adding geometry. Only touches corners on the {@code quad}'s true
     *  outer edge — internal lighting-subdivision cuts are left untouched. */
    @Unique
    private static void skirtCorners(float[] c, Direction face, boolean atUMin, boolean atUMax, boolean atVMin, boolean atVMax) {
        if (!atUMin && !atUMax && !atVMin && !atVMax) {
            return;
        }
        int axisU = (face == Direction.WEST || face == Direction.EAST) ? 2 : 0;
        int axisV = (face == Direction.DOWN || face == Direction.UP) ? 2 : 1;
        int[] sides = CORNER_UV_SIDES[face.ordinal()];
        for (int i = 0; i < 4; i++) {
            int uSide = sides[i * 2];
            int vSide = sides[i * 2 + 1];
            int ci = i * 3;
            if ((uSide < 0 && atUMin) || (uSide > 0 && atUMax)) {
                c[ci + axisU] += uSide * CRACK_SKIRT;
            }
            if ((vSide < 0 && atVMin) || (vSide > 0 && atVMax)) {
                c[ci + axisV] += vSide * CRACK_SKIRT;
            }
        }
    }

    // GreedyVanillaWorkState moved to hi.sierra.greedy_meshing.client package
    // to avoid mixin inner class loading restrictions
}
