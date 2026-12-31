    package hi.sierra.greedy_meshing.mixin.client.sodium;

//? if SODIUM {
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderCache;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
// Greedy Water is not yet supported on the UNOBFUSCATED (26.x) branch (see
// GreedyEligibility.isGreedyWaterSource) — the fabric-api fluid-rendering module's jar-in-jar
// resolution differs there and hasn't been verified.
//? if UNOBFUSCATED {

//?} else {
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
*///?} else if >=1.21.11 {
/*import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
*///?} else {
import net.minecraft.client.renderer.RenderType;
//?}
//? if UNOBFUSCATED {
/*import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
*///?} else {
import net.minecraft.client.renderer.block.model.BakedQuad;
//? if >=1.21.5 {
/*import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
*///?} else {
import net.minecraft.client.resources.model.BakedModel;
//?}
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import hi.sierra.greedy_meshing.GreedyEligibility;
import hi.sierra.greedy_meshing.GreedyMesher;
import hi.sierra.greedy_meshing.client.GreedyColorLightCompat;
import hi.sierra.greedy_meshing.client.GreedyDebugStore;
import hi.sierra.greedy_meshing.client.GreedyFaceLayerCache;
import hi.sierra.greedy_meshing.client.GreedyFaceVisibility;
import hi.sierra.greedy_meshing.client.GreedyLighting;
import hi.sierra.greedy_meshing.client.GreedyPerformanceStats;
import hi.sierra.greedy_meshing.client.GreedyRuntimeState;
import hi.sierra.greedy_meshing.client.GreedySectionCache;
import hi.sierra.greedy_meshing.client.GreedySpriteSupport;
import hi.sierra.greedy_meshing.client.sodium.GreedySodiumWorkState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

@Mixin(ChunkBuilderMeshingTask.class)
public abstract class SodiumChunkBuilderMeshingTaskMixin {
    @Unique
    private static final Logger GREEDY_MESHING$LOGGER = LoggerFactory.getLogger("greedy_meshing");
    @Unique
    private static final ThreadLocal<GreedySodiumWorkState> GREEDY_MESHING$STATE = ThreadLocal.withInitial(GreedySodiumWorkState::new);
    @Unique
    private static final ThreadLocal<BitSet[]> GREEDY_MESHING$VISIBLE = ThreadLocal.withInitial(GreedyMesher::createFaceMaskArray);
    @Inject(method = "execute", at = @At("HEAD"))
    private void greedyMeshing$beginSodiumTask(
            ChunkBuildContext buildContext,
            CancellationToken cancellationToken,
            CallbackInfoReturnable<ChunkBuildOutput> cir
    ) {
        RenderSection render = ((SodiumChunkBuilderTaskAccessor) (Object) this).greedyMeshing$getRender();
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        long sectionKey = SectionPos.asLong(render.getChunkX(), render.getChunkY(), render.getChunkZ());
        work.reset(buildContext, render.getOriginX(), render.getOriginY(), render.getOriginZ(), sectionKey);
        GreedyDebugStore.clearSection(sectionKey);
        GreedyPerformanceStats.clearSectionGeometry(sectionKey);
        if (work.greedyActive()) {
            work.world(getWorldSlice(buildContext));
        }
        GreedyPerformanceStats.onSodiumTaskHook();
    }

    @Inject(method = "execute", at = @At("RETURN"))
    private void greedyMeshing$endSodiumTask(
            ChunkBuildContext buildContext,
            CancellationToken cancellationToken,
            CallbackInfoReturnable<ChunkBuildOutput> cir
    ) {
        // Keep the (large, reusable) work state on its worker thread and just drop the references
        // into this build. Removing it reallocated ~200 KiB of arrays for every single section.
        GREEDY_MESHING$STATE.get().release();
    }

    //? if UNOBFUSCATED {
    /*@Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
            )
    )
    private void greedyMeshing$redirectSodiumRenderModel(
            BlockRenderer renderer,
            BlockStateModel model,
            BlockState state,
            BlockPos worldPos,
            BlockPos modelOffset
    ) {
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        work.blockRenderer(renderer);
        if (work.world() == null) {
            work.world(getWorldSlice(work.buildContext()));
        }

        if (work.world() == null || !work.hasOrigin()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        if (!greedyMeshing$isEligible(work, state, worldPos)) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        // ColorLight in vertex-colour mode bakes its light into the model quads, which merged quads
        // bypass: keep blocks next to coloured light on the normal path (no-op in GPU mode).
        if (GreedyColorLightCompat.mustStayPerBlock(worldPos.getX(), worldPos.getY(), worldPos.getZ())) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        int localX = modelOffset.getX();
        int localY = modelOffset.getY();
        int localZ = modelOffset.getZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }
    *///?} else if >=1.21.5 {
    /*@Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/model/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
            )
    )
    private void greedyMeshing$redirectSodiumRenderModel(
            BlockRenderer renderer,
            BlockStateModel model,
            BlockState state,
            BlockPos worldPos,
            BlockPos modelOffset
    ) {
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        work.blockRenderer(renderer);
        if (work.world() == null) {
            work.world(getWorldSlice(work.buildContext()));
        }

        if (work.world() == null || !work.hasOrigin()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        if (!greedyMeshing$isEligible(work, state, worldPos)) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        // ColorLight in vertex-colour mode bakes its light into the model quads, which merged quads
        // bypass: keep blocks next to coloured light on the normal path (no-op in GPU mode).
        if (GreedyColorLightCompat.mustStayPerBlock(worldPos.getX(), worldPos.getY(), worldPos.getZ())) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        int localX = modelOffset.getX();
        int localY = modelOffset.getY();
        int localZ = modelOffset.getZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }
    *///?} else {
    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
            )
    )
    private void greedyMeshing$redirectSodiumRenderModel(
            BlockRenderer renderer,
            BakedModel model,
            BlockState state,
            BlockPos worldPos,
            BlockPos modelOffset
    ) {
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        work.blockRenderer(renderer);
        if (work.world() == null) {
            work.world(getWorldSlice(work.buildContext()));
        }

        if (work.world() == null || !work.hasOrigin()) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        if (!greedyMeshing$isEligible(work, state, worldPos)) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        // ColorLight in vertex-colour mode bakes its light into the model quads, which merged quads
        // bypass: keep blocks next to coloured light on the normal path (no-op in GPU mode).
        if (GreedyColorLightCompat.mustStayPerBlock(worldPos.getX(), worldPos.getY(), worldPos.getZ())) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }

        int localX = modelOffset.getX();
        int localY = modelOffset.getY();
        int localZ = modelOffset.getZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.renderModel(model, state, worldPos, modelOffset);
            return;
        }
        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }
    //?}

    @Unique
    private static boolean greedyMeshing$isEligible(GreedySodiumWorkState work, BlockState state, BlockPos worldPos) {
        if (work.hasVerdictFor(state)) {
            return work.lastVerdictFor(state);
        }
        boolean verdict = GreedyEligibility.isGreedyOpaqueCube(state, work.world(), worldPos)
                && GreedySpriteSupport.supportsGreedySpriteSizes(state);
        work.rememberVerdict(state, verdict);
        return verdict;
    }

    /**
     * Water's fluid quads go through Sodium's own FluidRenderer.render(...), a code path entirely
     * separate from BlockRenderer.renderModel above — BlockState.getRenderShape() for water is
     * INVISIBLE, so the renderModel redirects above never see it. Only plain still-water source
     * blocks that pass GreedyEligibility.isGreedyWaterSource are captured; everything else falls
     * through to Sodium's normal per-block fluid rendering.
     */
    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;)V"
            )
    )
    private void greedyMeshing$redirectSodiumFluidRender(
            FluidRenderer renderer,
            LevelSlice levelSlice,
            BlockState state,
            FluidState fluidState,
            BlockPos worldPos,
            BlockPos modelOffset,
            TranslucentGeometryCollector collector,
            ChunkBuildBuffers buffers
    ) {
        try {
            greedyMeshing$redirectSodiumFluidRender0(renderer, levelSlice, state, fluidState, worldPos, modelOffset, collector, buffers);
        } catch (Throwable t) {
            if (!GREEDY_MESHING$FLUID_REDIRECT_ERROR_LOGGED) {
                GREEDY_MESHING$FLUID_REDIRECT_ERROR_LOGGED = true;
                GREEDY_MESHING$LOGGER.error("Greedy Meshing: exception capturing water block at {} for merging — "
                        + "falling back to normal rendering for this block. This warning only prints once.", worldPos, t);
            }
            renderer.render(levelSlice, state, fluidState, worldPos, modelOffset, collector, buffers);
        }
    }

    @Unique
    private static volatile boolean GREEDY_MESHING$FLUID_REDIRECT_ERROR_LOGGED = false;

    @Unique
    private void greedyMeshing$redirectSodiumFluidRender0(
            FluidRenderer renderer,
            LevelSlice levelSlice,
            BlockState state,
            FluidState fluidState,
            BlockPos worldPos,
            BlockPos modelOffset,
            TranslucentGeometryCollector collector,
            ChunkBuildBuffers buffers
    ) {
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.render(levelSlice, state, fluidState, worldPos, modelOffset, collector, buffers);
            return;
        }

        if (work.world() == null) {
            work.world(getWorldSlice(work.buildContext()));
        }

        if (work.world() == null || !work.hasOrigin()
                || !GreedyEligibility.isGreedyWaterSource(state, work.world(), worldPos)) {
            renderer.render(levelSlice, state, fluidState, worldPos, modelOffset, collector, buffers);
            return;
        }

        int localX = modelOffset.getX();
        int localY = modelOffset.getY();
        int localZ = modelOffset.getZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.render(levelSlice, state, fluidState, worldPos, modelOffset, collector, buffers);
            return;
        }
        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }

    @Inject(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;release()V"
            )
    )
    private void greedyMeshing$emitGreedyBeforeSodiumMeshBuild(
            ChunkBuildContext buildContext,
            CancellationToken cancellationToken,
            CallbackInfoReturnable<ChunkBuildOutput> cir
    ) {
        GreedySodiumWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            return;
        }

        if (work.eligibleCount() <= 0 || !work.hasOrigin() || work.blockRenderer() == null) {
            return;
        }

        if (work.world() == null) {
            work.world(getWorldSlice(buildContext));
            if (work.world() == null) {
                return;
            }
        }

        try {
            ChunkBuildBuffers buffers = ((SodiumChunkBuildContextAccessor) (Object) buildContext).greedyMeshing$getBuffers();
            TranslucentGeometryCollector collector = ((SodiumBlockRendererAccessor) (Object) work.blockRenderer()).greedyMeshing$getCollector();

            int baseX = work.baseX();
            int baseY = work.baseY();
            int baseZ = work.baseZ();
            long greedyBuildStartNanos = System.nanoTime();
            work.scratchLighting.applyDirectionalShade =
                    !GreedyRuntimeState.isInSableSubLevel(baseX >> 4, baseZ >> 4)
                    && !GreedyRuntimeState.isFlatLighting();
            BitSet[] visibleFaces = GREEDY_MESHING$VISIBLE.get();
            int[][] mergeKeys = work.faceMergeKeys();
            GreedySectionCache sectionCache = work.sectionCache;
            sectionCache.begin(work.world(), baseX, baseY, baseZ);
            work.scratchLighting.cache = sectionCache;
            GreedyFaceVisibility.populate(work.world(), sectionCache, work.sectionStates(), visibleFaces, mergeKeys,
                    baseX, baseY, baseZ, work.eligibleIndices(), work.eligibleCount());
            List<GreedyMesher.GreedyQuad> merged = GreedyMesher.meshWithKeys(
                    work.sectionStates(), visibleFaces, mergeKeys
            );

            List<GreedyDebugStore.DebugQuad> debugQuads = work.captureDebug() ? new ArrayList<>(merged.size()) : List.of();
            int emittedQuads = 0;
            int vanillaEquivalent = 0;
            boolean shaderPackActive = GreedyRuntimeState.isShaderPackActive();
            net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material lastMaterial = null;
            VertexConsumer lastConsumer = null;
            VertexConsumer emissiveConsumerCached = null;
            for (GreedyMesher.GreedyQuad quad : merged) {
                List<GreedyFaceLayerCache.FaceAppearance> layers = GreedyFaceLayerCache.resolve(quad.state(), quad.face());
                int blockFaces = quad.width() * quad.height();
                float top = GreedyLighting.waterSurfaceTop(work.world(), sectionCache, quad.state(),
                        baseX + quad.x(), baseY + quad.y(), baseZ + quad.z(), work.scratchTintPos);
                for (GreedyFaceLayerCache.FaceAppearance layer : layers) {
                    //? if UNOBFUSCATED {
                    /*net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material material = DefaultMaterials.forChunkLayer(layer.layer());
                    *///?} else {
                    net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material material =
                            quad.state().is(Blocks.WATER)
                                    ? DefaultMaterials.forFluidState(quad.state().getFluidState())
                                    : DefaultMaterials.forBlockState(quad.state());
                    //?}
                    VertexConsumer consumer;
                    if (material == lastMaterial) {
                        consumer = lastConsumer;
                    } else {
                        lastMaterial = material;
                        ChunkModelBuilder modelBuilder = buffers.get(material);
                        //? if >=26.4 {
                        /*consumer = new hi.sierra.greedy_meshing.client.sodium.GreedySodiumQuadConsumer(modelBuilder, material, collector);
                        *///?} else {
                        consumer = modelBuilder.asFallbackVertexConsumer(material, collector);
                        //?}
                        lastConsumer = consumer;
                    }
                    if (consumer == null) continue;
                    //? if >=26.4 {
                    /*((hi.sierra.greedy_meshing.client.sodium.GreedySodiumQuadConsumer) consumer).sprite(layer.sprite());
                    *///?}

                    if (shaderPackActive || !layer.supportsMergedShader()) {
                        emittedQuads += emitTiledQuads(consumer, quad, top,
                                layer.sprite().getU0(), layer.sprite().getU1(),
                                layer.sprite().getV0(), layer.sprite().getV1(),
                                layer.tinted(), layer.tintIndex(), work.world(), baseX, baseY, baseZ, work, false);
                    } else {
                        emittedQuads += emitMergedQuad(consumer, quad, top,
                                layer.sprite().getU0(), layer.sprite().getU1(),
                                layer.sprite().getV0(), layer.sprite().getV1(),
                                layer.tinted(), layer.tintIndex(), work.world(), baseX, baseY, baseZ, work,
                                layer.spriteWidth(), visibleFaces[quad.face().ordinal()]);
                    }
                    TextureAtlasSprite emissive = layer.emissive();
                    if (emissive != null) {
                        if (emissiveConsumerCached == null) {
                            //? if UNOBFUSCATED {
                            /*net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material emissiveMaterial =
                                    DefaultMaterials.forChunkLayer(ChunkSectionLayer.CUTOUT);
                            *///?} else if >=1.21.11 {
                            /*net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material emissiveMaterial =
                                    DefaultMaterials.forChunkLayer(ChunkSectionLayer.CUTOUT);
                            *///?} else {
                            net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material emissiveMaterial = DefaultMaterials.CUTOUT;
                            //?}
                            //? if >=26.4 {
                            /*emissiveConsumerCached = new hi.sierra.greedy_meshing.client.sodium.GreedySodiumQuadConsumer(
                                    buffers.get(emissiveMaterial), emissiveMaterial, collector);
                            *///?} else {
                            emissiveConsumerCached = buffers.get(emissiveMaterial)
                                    .asFallbackVertexConsumer(emissiveMaterial, collector);
                            //?}
                        }
                        //? if >=26.4 {
                        /*((hi.sierra.greedy_meshing.client.sodium.GreedySodiumQuadConsumer) emissiveConsumerCached).sprite(emissive);
                        *///?}
                        if (emissiveConsumerCached != null) {
                            if (!shaderPackActive && layer.emissiveSupportsMergedShader()) {
                                emittedQuads += emitMergedEmissiveQuad(emissiveConsumerCached, quad, top,
                                        emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                        emissive.contents().width(), work);
                            } else {
                                emittedQuads += emitTiledQuads(emissiveConsumerCached, quad, top,
                                        emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                        false, -1, work.world(), baseX, baseY, baseZ, work, true);
                            }
                        }
                    }
                    vanillaEquivalent += blockFaces;
                }
                if (work.captureDebug()) {
                    debugQuads.add(toDebugQuad(quad, top, baseX, baseY, baseZ));
                }
            }
            if (!merged.isEmpty()) {
                GreedyPerformanceStats.onGreedySectionBuilt(work.eligibleCount(), merged.size(), emittedQuads, vanillaEquivalent);
                GreedyPerformanceStats.recordBuildNanos(System.nanoTime() - greedyBuildStartNanos);
                GreedyPerformanceStats.setSectionGeometry(work.sectionKey(), emittedQuads, vanillaEquivalent);
            }

            if (work.captureDebug()) {
                GreedyDebugStore.setSectionQuads(work.sectionKey(), debugQuads);
            }
        } catch (Throwable t) {
            GREEDY_MESHING$LOGGER.error("Greedy Meshing: exception while emitting merged quads for section at ({}, {}, {}): "
                    + "this section's greedy geometry (and possibly the whole chunk build) was lost",
                    work.baseX(), work.baseY(), work.baseZ(), t);
        }
    }

    @Unique
    private static BlockAndTintGetter getWorldSlice(ChunkBuildContext context) {
        BlockRenderCache cache = ((SodiumChunkBuildContextAccessor) (Object) context).greedyMeshing$getCache();
        return cache.getWorldSlice();
    }

    @Unique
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

    private static final int GREEDY_MESHING$LIGHT_STEP = 4;

    @Unique
    private static int emitMergedQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            boolean applyTint, int tintIndex, BlockAndTintGetter world,
            int baseX, int baseY, int baseZ,
            GreedySodiumWorkState work,
            int spriteSize,
            BitSet visible
    ) {
        int W = quad.width(), H = quad.height();
        if (W == 1 && H == 1) {
            emitSodiumSubQuad(consumer, quad, top, 0, 0, 1, 1, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, world, baseX, baseY, baseZ, work, true, spriteSize, 0);
            return 1;
        }
        int skirtMask = greedyMeshing$computeSkirtMask(visible, quad.face(), quad.x(), quad.y(), quad.z(), W, H);
        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        if (GreedyLighting.isUniformQuad(world, quad, baseX, baseY, baseZ, GREEDY_MESHING$LIGHT_STEP,
                applyTint, tintIndex, blockColors, work.scratchTintPos, work.scratchLighting)) {
            emitSodiumSubQuad(consumer, quad, top, 0, 0, W, H, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, world, baseX, baseY, baseZ, work, false, spriteSize, skirtMask);
            return 1;
        }
        int count = 0;
        for (int sv = 0; sv < H; sv += GREEDY_MESHING$LIGHT_STEP) {
            int sh = Math.min(GREEDY_MESHING$LIGHT_STEP, H - sv);
            for (int su = 0; su < W; su += GREEDY_MESHING$LIGHT_STEP) {
                int sw = Math.min(GREEDY_MESHING$LIGHT_STEP, W - su);
                emitSodiumSubQuad(consumer, quad, top, su, sv, sw, sh, W, H, u0, u1, v0, v1,
                        applyTint, tintIndex, world, baseX, baseY, baseZ, work, false, spriteSize, skirtMask);
                count++;
            }
        }
        return count;
    }

    @Unique
    private static int emitMergedEmissiveQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            int spriteSize, GreedySodiumWorkState work
    ) {
        Direction face = quad.face();
        float[] c = work.scratchCorners;
        cornersInto(face, quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), c, top);
        float nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
        float ox = nx * 0.05f, oy = ny * 0.05f, oz = nz * 0.05f;
        boolean flipV = face.getAxis().isHorizontal();
        float vv0 = flipV ? v1 : v0, vv1 = flipV ? v0 : v1;
        float cu = (u0 + u1) * 0.5f, cv = (vv0 + vv1) * 0.5f;
        float faceAlpha = GreedySpriteSupport.mergedFaceAlpha(face, spriteSize);
        for (int i = 0; i < 4; i++) {
            int ci = i * 3;
            consumer.addVertex(c[ci] + ox, c[ci + 1] + oy, c[ci + 2] + oz)
                    .setColor(1.0f, 1.0f, 1.0f, faceAlpha)
                    .setUv(cu, cv).setLight(0xF000F0).setNormal(nx, ny, nz);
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
    private static final float GREEDY_MESHING$CRACK_SKIRT = 1f / 128f;

    // (uSide, vSide) per corner index, matching the cornersInto winding below: +1 means the
    // corner sits on that axis's max edge, -1 its min edge. Indexed by Direction.ordinal()
    // (DOWN, UP, NORTH, SOUTH, WEST, EAST).
    @Unique
    private static final int[][] GREEDY_MESHING$CORNER_UV_SIDES = {
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // DOWN
            { -1,  1,  1,  1,  1, -1, -1, -1 }, // UP
            {  1, -1, -1, -1, -1,  1,  1,  1 }, // NORTH
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // SOUTH
            { -1, -1,  1, -1,  1,  1, -1,  1 }, // WEST
            {  1, -1, -1, -1, -1,  1,  1,  1 }, // EAST
    };

    @Unique
    private static void greedyMeshing$skirtCorners(float[] c, Direction face, boolean atUMin, boolean atUMax, boolean atVMin, boolean atVMax) {
        if (!atUMin && !atUMax && !atVMin && !atVMax) {
            return;
        }
        int axisU = (face == Direction.WEST || face == Direction.EAST) ? 2 : 0;
        int axisV = (face == Direction.DOWN || face == Direction.UP) ? 2 : 1;
        int[] sides = GREEDY_MESHING$CORNER_UV_SIDES[face.ordinal()];
        for (int i = 0; i < 4; i++) {
            int uSide = sides[i * 2];
            int vSide = sides[i * 2 + 1];
            int ci = i * 3;
            if ((uSide < 0 && atUMin) || (uSide > 0 && atUMax)) {
                c[ci + axisU] += uSide * GREEDY_MESHING$CRACK_SKIRT;
            }
            if ((vSide < 0 && atVMin) || (vSide > 0 && atVMax)) {
                c[ci + axisV] += vSide * GREEDY_MESHING$CRACK_SKIRT;
            }
        }
    }

    @Unique
    private static void emitSodiumSubQuad(
            VertexConsumer consumer, GreedyMesher.GreedyQuad quad, float top,
            int offU, int offV, int subW, int subH, int fullW, int fullH,
            float u0, float u1, float v0, float v1,
            boolean applyTint, int tintIndex, BlockAndTintGetter world,
            int baseX, int baseY, int baseZ,
            GreedySodiumWorkState work,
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
        cornersInto(face, sx, sy, sz, subW, subH, c, top);
        if (!fullAO && GreedyRuntimeState.requiresCrackSafeSubdivision()) {
            greedyMeshing$skirtCorners(c, face,
                    offU == 0 && (skirtMask & 1) != 0,
                    offU + subW == fullW && (skirtMask & 2) != 0,
                    offV == 0 && (skirtMask & 4) != 0,
                    offV + subH == fullH && (skirtMask & 8) != 0);
        }
        float nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
        boolean flipV = face.getAxis().isHorizontal();
        float vv0 = flipV ? v1 : v0, vv1 = flipV ? v0 : v1;
        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        BlockPos.MutableBlockPos tintPos = work.scratchTintPos;
        GreedyLighting.Scratch lighting = work.scratchLighting;
        int[][] cb = work.scratchCornerBlocks;
        greedyMeshing$cornerBlockPositionsInto(face, sx, sy, sz, subW, subH, baseX, baseY, baseZ, cb);
        float[] brightness = work.scratchBrightness;
        float[] tintR = work.scratchTintR, tintG = work.scratchTintG, tintB = work.scratchTintB;
        int[] lightmap = work.scratchLightmap;

        GreedyLighting.computeSubQuadLightingAndTint(
                world, quad.state(), face, subW, subH, cb,
                applyTint, tintIndex, blockColors, tintPos, lighting,
                brightness, lightmap, tintR, tintG, tintB
        );

        float faceAlpha = GreedySpriteSupport.mergedFaceAlpha(face, spriteSize);
        float cu = (u0 + u1) * 0.5f, cv = (vv0 + vv1) * 0.5f;
        consumer.addVertex(c[0],c[1],c[2]).setColor(brightness[0]*tintR[0],brightness[0]*tintG[0],brightness[0]*tintB[0],faceAlpha).setUv(cu,cv).setLight(lightmap[0]).setNormal(nx,ny,nz);
        consumer.addVertex(c[3],c[4],c[5]).setColor(brightness[1]*tintR[1],brightness[1]*tintG[1],brightness[1]*tintB[1],faceAlpha).setUv(cu,cv).setLight(lightmap[1]).setNormal(nx,ny,nz);
        consumer.addVertex(c[6],c[7],c[8]).setColor(brightness[2]*tintR[2],brightness[2]*tintG[2],brightness[2]*tintB[2],faceAlpha).setUv(cu,cv).setLight(lightmap[2]).setNormal(nx,ny,nz);
        consumer.addVertex(c[9],c[10],c[11]).setColor(brightness[3]*tintR[3],brightness[3]*tintG[3],brightness[3]*tintB[3],faceAlpha).setUv(cu,cv).setLight(lightmap[3]).setNormal(nx,ny,nz);
    }

    private static int emitTiledQuads(
            VertexConsumer consumer,
            GreedyMesher.GreedyQuad quad,
            float top,
            float u0,
            float u1,
            float v0,
            float v1,
            boolean applyTint,
            int tintIndex,
            BlockAndTintGetter world,
            int baseX,
            int baseY,
            int baseZ,
            GreedySodiumWorkState work,
            boolean fullbright
    ) {
        float[] c = work.scratchCorners;
        BlockPos.MutableBlockPos tintPos = work.scratchTintPos;
        cornersInto(quad.face(), quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), c, top);
        float nx = quad.face().getStepX(), ny = quad.face().getStepY(), nz = quad.face().getStepZ();

        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        GreedyLighting.Scratch lighting = work.scratchLighting;

        int W = quad.width();
        int H = quad.height();
        int count = 0;

        // Side faces need V-flip to keep textures upright (e.g., grass overlay)
        boolean flipV = quad.face().getAxis().isHorizontal();
        float vv0 = flipV ? v1 : v0;
        float vv1 = flipV ? v0 : v1;

        for (int tv = 0; tv < H; tv++) {
            for (int tu = 0; tu < W; tu++) {
                float fu0 = (float) tu / W, fu1 = (float) (tu + 1) / W;
                float fv0 = (float) tv / H, fv1 = (float) (tv + 1) / H;

                // Interpolate the 4 corners of this tile from the merged quad corners
                float x00 = interpolate(c, fu0, fv0, 0), y00 = interpolate(c, fu0, fv0, 1), z00 = interpolate(c, fu0, fv0, 2);
                float x10 = interpolate(c, fu1, fv0, 0), y10 = interpolate(c, fu1, fv0, 1), z10 = interpolate(c, fu1, fv0, 2);
                float x11 = interpolate(c, fu1, fv1, 0), y11 = interpolate(c, fu1, fv1, 1), z11 = interpolate(c, fu1, fv1, 2);
                float x01 = interpolate(c, fu0, fv1, 0), y01 = interpolate(c, fu0, fv1, 1), z01 = interpolate(c, fu0, fv1, 2);

                // Compute the world block position for this tile for lighting/tint
                int wx = tileBlockCoord(baseX, c, 0, quad.face().getStepX(), fu0, fv0);
                int wy = tileBlockCoord(baseY, c, 1, quad.face().getStepY(), fu0, fv0);
                int wz = tileBlockCoord(baseZ, c, 2, quad.face().getStepZ(), fu0, fv0);

                if (fullbright) {
                    java.util.Arrays.fill(lighting.brightness, 1.0f);
                    java.util.Arrays.fill(lighting.lightmap, 0xF000F0);
                } else {
                    GreedyLighting.computeTileLighting(world, quad.state(), quad.face(), wx, wy, wz, lighting);
                }
                int tint = applyTint ? GreedyLighting.tintColorForTile(quad.state(), world, wx, wy, wz, tintPos, blockColors, tintIndex) : 0xFFFFFF;
                float tintR = ((tint >> 16) & 0xFF) / 255.0f;
                float tintG = ((tint >> 8) & 0xFF) / 255.0f;
                float tintB = (tint & 0xFF) / 255.0f;

                if (fullbright) {
                    // Keep the emissive companion in front of the base face even at long range,
                    // where a 0.001-block separation is below depth-buffer precision.
                    x00 += nx * 0.05f; y00 += ny * 0.05f; z00 += nz * 0.05f;
                    x10 += nx * 0.05f; y10 += ny * 0.05f; z10 += nz * 0.05f;
                    x11 += nx * 0.05f; y11 += ny * 0.05f; z11 += nz * 0.05f;
                    x01 += nx * 0.05f; y01 += ny * 0.05f; z01 += nz * 0.05f;
                }
                consumer.addVertex(x00, y00, z00)
                        .setColor(lighting.brightness[0] * tintR, lighting.brightness[0] * tintG, lighting.brightness[0] * tintB, 1.0f)
                        .setUv(u0, vv0).setLight(lighting.lightmap[0]).setNormal(nx, ny, nz);
                consumer.addVertex(x10, y10, z10)
                        .setColor(lighting.brightness[1] * tintR, lighting.brightness[1] * tintG, lighting.brightness[1] * tintB, 1.0f)
                        .setUv(u1, vv0).setLight(lighting.lightmap[1]).setNormal(nx, ny, nz);
                consumer.addVertex(x11, y11, z11)
                        .setColor(lighting.brightness[2] * tintR, lighting.brightness[2] * tintG, lighting.brightness[2] * tintB, 1.0f)
                        .setUv(u1, vv1).setLight(lighting.lightmap[2]).setNormal(nx, ny, nz);
                consumer.addVertex(x01, y01, z01)
                        .setColor(lighting.brightness[3] * tintR, lighting.brightness[3] * tintG, lighting.brightness[3] * tintB, 1.0f)
                        .setUv(u0, vv1).setLight(lighting.lightmap[3]).setNormal(nx, ny, nz);

                count++;
            }
        }
        return count;
    }

    /**
     * Bilinear interpolation within the merged quad's 4 corners.
     * c is a 12-element array: [x0,y0,z0, x1,y1,z1, x2,y2,z2, x3,y3,z3]
     * Corners are ordered: 0=bottom-left, 1=bottom-right, 2=top-right, 3=top-left
     * fu goes along edge 0->1, fv goes along edge 0->3.
     */
    @Unique
    private static float interpolate(float[] c, float fu, float fv, int axis) {
        float bottom = c[0 + axis] + (c[3 + axis] - c[0 + axis]) * fu;
        float top    = c[9 + axis] + (c[6 + axis] - c[9 + axis]) * fu;
        return bottom + (top - bottom) * fv;
    }

    /**
     * Compute the world block coordinate for a tile at fractional position (fu, fv)
     * within the merged quad. We floor the interpolated local position and offset
     * inward along the face normal so the lighting sample hits the correct block.
     */
    @Unique
    private static int tileBlockCoord(int base, float[] c, int axis, int faceStep, float fu, float fv) {
        float center = interpolate(c, fu + 0.001f, fv + 0.001f, axis);
        int local = (int) Math.floor(center);
        // Offset by face step to sample the block behind the face (the solid block)
        if (faceStep > 0) {
            local = Math.max(0, local - 1 + faceStep);
        }
        return base + local;
    }

    @Unique
    private static void greedyMeshing$cornerBlockPositionsInto(Direction face, int qx, int qy, int qz, int w, int h, int baseX, int baseY, int baseZ, int[][] cb) {
        int x = baseX + qx;
        int y = baseY + qy;
        int z = baseZ + qz;
        switch (face) {
            case NORTH -> {
                cb[0][0]=x+w-1; cb[0][1]=y;     cb[0][2]=z;
                cb[1][0]=x;     cb[1][1]=y;     cb[1][2]=z;
                cb[2][0]=x;     cb[2][1]=y+h-1; cb[2][2]=z;
                cb[3][0]=x+w-1; cb[3][1]=y+h-1; cb[3][2]=z;
            }
            case SOUTH -> {
                cb[0][0]=x;     cb[0][1]=y;     cb[0][2]=z;
                cb[1][0]=x+w-1; cb[1][1]=y;     cb[1][2]=z;
                cb[2][0]=x+w-1; cb[2][1]=y+h-1; cb[2][2]=z;
                cb[3][0]=x;     cb[3][1]=y+h-1; cb[3][2]=z;
            }
            case WEST -> {
                cb[0][0]=x; cb[0][1]=y;     cb[0][2]=z;
                cb[1][0]=x; cb[1][1]=y;     cb[1][2]=z+w-1;
                cb[2][0]=x; cb[2][1]=y+h-1; cb[2][2]=z+w-1;
                cb[3][0]=x; cb[3][1]=y+h-1; cb[3][2]=z;
            }
            case EAST -> {
                cb[0][0]=x; cb[0][1]=y;     cb[0][2]=z+w-1;
                cb[1][0]=x; cb[1][1]=y;     cb[1][2]=z;
                cb[2][0]=x; cb[2][1]=y+h-1; cb[2][2]=z;
                cb[3][0]=x; cb[3][1]=y+h-1; cb[3][2]=z+w-1;
            }
            case DOWN -> {
                cb[0][0]=x;     cb[0][1]=y; cb[0][2]=z;
                cb[1][0]=x+w-1; cb[1][1]=y; cb[1][2]=z;
                cb[2][0]=x+w-1; cb[2][1]=y; cb[2][2]=z+h-1;
                cb[3][0]=x;     cb[3][1]=y; cb[3][2]=z+h-1;
            }
            case UP -> {
                cb[0][0]=x;     cb[0][1]=y; cb[0][2]=z+h-1;
                cb[1][0]=x+w-1; cb[1][1]=y; cb[1][2]=z+h-1;
                cb[2][0]=x+w-1; cb[2][1]=y; cb[2][2]=z;
                cb[3][0]=x;     cb[3][1]=y; cb[3][2]=z;
            }
        }
    }

    @Unique
    private static float[] corners(GreedyMesher.GreedyQuad quad, float top) {
        float[] c = new float[12];
        cornersInto(quad.face(), quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), c, top);
        return c;
    }

    @Unique
    private static void cornersInto(Direction face, int qx, int qy, int qz, int w, int h, float[] c, float top) {
        float x0 = qx;
        float y0 = qy;
        float z0 = qz;
        float x1, y1, z1;
        switch (face) {
            case NORTH -> {
                x1 = x0 + w; y1 = y0 + h - 1 + top; z1 = z0;
                c[0]=x1; c[1]=y0; c[2]=z1; c[3]=x0; c[4]=y0; c[5]=z1;
                c[6]=x0; c[7]=y1; c[8]=z1; c[9]=x1; c[10]=y1; c[11]=z1;
            }
            case SOUTH -> {
                x1 = x0 + w; y1 = y0 + h - 1 + top; z1 = z0 + 1.0f;
                c[0]=x0; c[1]=y0; c[2]=z1; c[3]=x1; c[4]=y0; c[5]=z1;
                c[6]=x1; c[7]=y1; c[8]=z1; c[9]=x0; c[10]=y1; c[11]=z1;
            }
            case WEST -> {
                y1 = y0 + h - 1 + top; z1 = z0 + w; x1 = x0;
                c[0]=x1; c[1]=y0; c[2]=z0; c[3]=x1; c[4]=y0; c[5]=z1;
                c[6]=x1; c[7]=y1; c[8]=z1; c[9]=x1; c[10]=y1; c[11]=z0;
            }
            case EAST -> {
                y1 = y0 + h - 1 + top; z1 = z0 + w; x1 = x0 + 1.0f;
                c[0]=x1; c[1]=y0; c[2]=z1; c[3]=x1; c[4]=y0; c[5]=z0;
                c[6]=x1; c[7]=y1; c[8]=z0; c[9]=x1; c[10]=y1; c[11]=z1;
            }
            case DOWN -> {
                x1 = x0 + w; z1 = z0 + h; y1 = y0;
                c[0]=x0; c[1]=y1; c[2]=z0; c[3]=x1; c[4]=y1; c[5]=z0;
                c[6]=x1; c[7]=y1; c[8]=z1; c[9]=x0; c[10]=y1; c[11]=z1;
            }
            case UP -> {
                x1 = x0 + w; z1 = z0 + h; y1 = y0 + top;
                c[0]=x0; c[1]=y1; c[2]=z1; c[3]=x1; c[4]=y1; c[5]=z1;
                c[6]=x1; c[7]=y1; c[8]=z0; c[9]=x0; c[10]=y1; c[11]=z0;
            }
        }
    }

}
//?}
