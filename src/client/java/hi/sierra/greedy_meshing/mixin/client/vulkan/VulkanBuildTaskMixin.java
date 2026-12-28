package hi.sierra.greedy_meshing.mixin.client.vulkan;

//? if VULKANMOD {
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.build.RenderRegion;
import net.vulkanmod.render.chunk.build.renderer.BlockRenderer;
import net.vulkanmod.render.chunk.build.renderer.FluidRenderer;
import net.vulkanmod.render.chunk.build.task.BuildTask;
import net.vulkanmod.render.chunk.build.thread.BuilderResources;
import net.vulkanmod.render.chunk.cull.QuadFacing;
import net.vulkanmod.render.vertex.TerrainBufferBuilder;
import net.vulkanmod.render.vertex.TerrainBuilder;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.util.ColorUtil;
import org.joml.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
*///?} else if >=1.21.5 {
/*import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.world.level.BlockAndTintGetter;
*///?} else {
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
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
// Greedy Water is not yet supported on the UNOBFUSCATED (26.x) branch (see
// GreedyEligibility.isGreedyWaterSource) — the fabric-api fluid-rendering module's jar-in-jar
// resolution differs there and hasn't been verified.
//? if UNOBFUSCATED {

//?} else {
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
//?}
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
import hi.sierra.greedy_meshing.client.vulkan.GreedyVulkanWorkState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * VulkanMod greedy-meshing integration (PROTOTYPE).
 *
 * <p>VulkanMod replaces both Sodium's and vanilla's chunk renderers with its own pipeline, so
 * neither {@code SodiumChunkBuilderMeshingTaskMixin} nor {@code SectionCompilerMixin} ever runs
 * under VulkanMod. This mixin is the third integration path, hooking VulkanMod's
 * {@code BuildTask.compile(...)} the same way the Sodium path hooks {@code ChunkBuilderMeshingTask}:
 *
 * <ol>
 *   <li>HEAD: set up the per-thread work state, capture the {@link BuilderResources} and section origin.</li>
 *   <li>{@link Redirect} on {@code BlockRenderer.renderBlock}: capture greedy-eligible opaque cubes
 *       and skip VulkanMod's normal per-block rendering for them.</li>
 *   <li>Before the first {@code TerrainBuilder.endDrawing()} (buffer finalization): run the greedy
 *       mesher and emit the result into VulkanMod's per-facing SOLID buffers.</li>
 * </ol>
 *
 * <p>This emits genuinely <em>merged</em> quads: one quad per greedy run (lighting-subdivided into
 * at most {@code LIGHT_STEP}-sized sub-quads so AO/light stays smooth), with UV set to the sprite
 * <em>centre</em> and the face id packed into colour alpha (IDs 246..251 = 246 + Direction.ordinal).
 * {@link VulkanShaderMixin} patches VulkanMod's terrain shaders to decode that face id and re-tile
 * the UV per block from {@code fract(position)} — the SPIR-V equivalent of the Sodium path's
 * {@code SodiumShaderLoaderMixin}. That's where the actual vertex-count reduction comes from.
 *
 * <p><b>Verify points on real hardware</b> (no Vulkan GPU in CI): (a) colour channel order in
 * {@code TerrainBufferBuilder.vertex}'s packed int — alpha is the high byte in both ARGB/ABGR so the
 * face id is safe, but RGB tint order is assumed ARGB like vanilla; (b) that the SOLID buffers are in
 * a building state at emit time (begun by {@code setupBufferBuilders} at compile start); (c) that
 * {@code fract(position)} in VulkanMod's reconstructed vertex position is block-aligned (ModelOffset +
 * baseOffset are integer block offsets, so it is).
 */
@Mixin(BuildTask.class)
public abstract class VulkanBuildTaskMixin {
    // BuildTask's own region field (set at construction, valid throughout compile).
    // RenderRegion implements BlockAndTintGetter, so the greedy helpers read it directly.
    // (section lives on the parent ChunkTask — read via VulkanChunkTaskAccessor, not @Shadow.)
    @Shadow
    private RenderRegion region;

    @Unique
    private static final ThreadLocal<GreedyVulkanWorkState> GREEDY_MESHING$STATE = ThreadLocal.withInitial(GreedyVulkanWorkState::new);
    @Unique
    private static final ThreadLocal<BitSet[]> GREEDY_MESHING$VISIBLE = ThreadLocal.withInitial(GreedyMesher::createFaceMaskArray);

    @Inject(method = "compile", at = @At("HEAD"))
    private void greedyMeshing$beginVulkanTask(
            float camX, float camY, float camZ, BuilderResources builderResources,
            CallbackInfoReturnable<?> cir
    ) {
        GreedyVulkanWorkState work = GREEDY_MESHING$STATE.get();
        work.reset(builderResources);
        work.world(this.region);
        RenderSection section = ((VulkanChunkTaskAccessor) (Object) this).greedyMeshing$getSection();
        if (section == null) {
            return;
        }
        int ox = section.xOffset(), oy = section.yOffset(), oz = section.zOffset();
        work.setOrigin(ox, oy, oz, SectionPos.asLong(ox >> 4, oy >> 4, oz >> 4));
    }

    @Inject(method = "compile", at = @At("RETURN"))
    private void greedyMeshing$endVulkanTask(
            float camX, float camY, float camZ, BuilderResources builderResources,
            CallbackInfoReturnable<?> cir
    ) {
        GreedySectionCache.forThread().end();
        GREEDY_MESHING$STATE.get().release();
    }

    /**
     * Capture greedy-eligible opaque cubes instead of letting VulkanMod render them per-block.
     * Everything else falls through to the original render path unchanged.
     */
    @Redirect(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/vulkanmod/render/chunk/build/renderer/BlockRenderer;renderBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lorg/joml/Vector3f;)V"
            )
    )
    private void greedyMeshing$redirectVulkanRenderBlock(
            BlockRenderer renderer,
            BlockState state,
            BlockPos worldPos,
            Vector3f pos
    ) {
        GreedyVulkanWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.renderBlock(state, worldPos, pos);
            return;
        }

        BlockAndTintGetter world = work.world();
        if (world == null || !work.hasOrigin() || !greedyMeshing$isEligible(work, state, world, worldPos)) {
            renderer.renderBlock(state, worldPos, pos);
            return;
        }

        int localX = worldPos.getX() - work.baseX();
        int localY = worldPos.getY() - work.baseY();
        int localZ = worldPos.getZ() - work.baseZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.renderBlock(state, worldPos, pos);
            return;
        }

        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }

    @Unique
    private static boolean greedyMeshing$isEligible(
            GreedyVulkanWorkState work, BlockState state, BlockAndTintGetter world, BlockPos worldPos
    ) {
        if (work.hasVerdictFor(state)) {
            return work.lastVerdictFor(state);
        }
        boolean verdict = GreedyEligibility.isGreedyOpaqueCube(state, world, worldPos)
                && GreedySpriteSupport.supportsGreedySpriteSizes(state);
        work.rememberVerdict(state, verdict);
        return verdict;
    }

    // Water's fluid quads are emitted through builderResources.fluidRenderer.renderLiquid(...), a
    // code path entirely separate from BlockRenderer.renderBlock above — BlockState.getRenderShape()
    // for water is INVISIBLE so it never reaches that redirect. Only plain still-water source blocks
    // that pass GreedyEligibility.isGreedyWaterSource are captured; everything else falls through to
    // VulkanMod's normal per-block fluid rendering. Not yet wired up on the UNOBFUSCATED (26.x)
    // branch — see the import guard above and GreedyEligibility.isGreedyWaterSource, which always
    // returns false there, making this omission a no-op rather than a behavior change.
    //
    // NOTE: this redirect + the merge-key/emission logic below are currently dead code on ALL
    // versions — GreedyEligibility.isGreedyWaterSource also unconditionally returns false whenever
    // VulkanMod is present (a separate, non-version-gated check), because VulkanMod's per-quad
    // translucency depth-sort visibly breaks (flickering/disappearing faces, confirmed in-game) when
    // water is merged into large quads. Left in place rather than deleted in case a future fix (e.g.
    // capping water sub-quad size to preserve sort granularity) makes this viable — see the
    // VULKANMOD_PRESENT comment in GreedyEligibility.java for the full explanation.
    //? if UNOBFUSCATED {
    
    //?} else {
    @Redirect(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/vulkanmod/render/chunk/build/renderer/FluidRenderer;renderLiquid(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;)V"
            )
    )
    private void greedyMeshing$redirectVulkanRenderLiquid(
            FluidRenderer renderer,
            BlockState state,
            FluidState fluidState,
            BlockPos pos
    ) {
        GreedyVulkanWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            renderer.renderLiquid(state, fluidState, pos);
            return;
        }

        BlockAndTintGetter world = work.world();
        if (world == null || !work.hasOrigin() || !GreedyEligibility.isGreedyWaterSource(state, world, pos)) {
            renderer.renderLiquid(state, fluidState, pos);
            return;
        }

        int localX = pos.getX() - work.baseX();
        int localY = pos.getY() - work.baseY();
        int localZ = pos.getZ() - work.baseZ();
        if (localX < 0 || localX >= 16 || localY < 0 || localY >= 16 || localZ < 0 || localZ >= 16) {
            renderer.renderLiquid(state, fluidState, pos);
            return;
        }

        work.addEligible(GreedyMesher.index(localX, localY, localZ), state);
    }
    //?}

    /**
     * Right before VulkanMod finalizes its buffers, mesh the captured blocks and emit the result
     * into the SOLID buffer. ordinal = 0 fires before the first {@code end()} in the finalization
     * loop, i.e. after every {@code renderBlock} call but before any buffer is closed.
     */
    @Inject(
            method = "compile",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/vulkanmod/render/vertex/TerrainBuilder;endDrawing()Lnet/vulkanmod/render/vertex/TerrainBuilder$DrawState;",
                    ordinal = 0
            )
    )
    private void greedyMeshing$emitGreedyBeforeVulkanFinalize(
            float camX, float camY, float camZ, BuilderResources builderResources,
            CallbackInfoReturnable<?> cir
    ) {
        GreedyVulkanWorkState work = GREEDY_MESHING$STATE.get();
        if (!work.greedyActive()) {
            return;
        }

        // endDrawing() is called once per TerrainRenderType inside compile()'s finalization loop, and
        // this @Inject fires on every one of those calls. Emit exactly once per compile, otherwise the
        // merged geometry is appended into the buffer ~5 times over (the duplicate-chunk artifact).
        if (work.hasEmitted()) {
            return;
        }
        work.markEmitted();

        // Drop any stale wireframe quads for this section before re-capturing (mirrors the Sodium path,
        // so a section that stops being greedy doesn't keep its old outline).
        if (work.captureDebug()) {
            GreedyDebugStore.clearSection(work.sectionKey());
            GreedyPerformanceStats.clearSectionGeometry(work.sectionKey());
        }

        BlockAndTintGetter world = work.world();
        if (work.eligibleCount() <= 0 || world == null || !work.hasOrigin()) {
            return;
        }

        int baseX = work.baseX();
        int baseY = work.baseY();
        int baseZ = work.baseZ();
        long greedyBuildStartNanos = System.nanoTime();
        work.scratchLighting.applyDirectionalShade =
                !GreedyRuntimeState.isInSableSubLevel(baseX >> 4, baseZ >> 4)
                    && !GreedyRuntimeState.isFlatLighting();
        BitSet[] visibleFaces = GREEDY_MESHING$VISIBLE.get();
        int[][] mergeKeys = work.faceMergeKeys();
        GreedySectionCache sectionCache = GreedySectionCache.forThread();
        sectionCache.begin(world, baseX, baseY, baseZ);
        work.scratchLighting.cache = sectionCache;
        GreedyFaceVisibility.populate(world, sectionCache, work.sectionStates(), visibleFaces, mergeKeys,
                baseX, baseY, baseZ, work.eligibleIndices(), work.eligibleCount());
        List<GreedyMesher.GreedyQuad> merged = GreedyMesher.meshWithKeys(
                work.sectionStates(), visibleFaces, mergeKeys
        );
        if (merged.isEmpty()) {
            return;
        }

        TerrainBuilder solid = builderResources.builderPack.builder(TerrainRenderType.getRemapped(TerrainRenderType.SOLID));
        TerrainBuilder translucent = builderResources.builderPack.builder(TerrainRenderType.getRemapped(TerrainRenderType.TRANSLUCENT));
        boolean backFaceCulling = net.vulkanmod.Initializer.CONFIG != null
                && net.vulkanmod.Initializer.CONFIG.backFaceCulling;

        boolean captureDebug = work.captureDebug();
        List<GreedyDebugStore.DebugQuad> debugQuads = captureDebug ? new ArrayList<>(merged.size()) : List.of();

        int emittedQuads = 0;
        int vanillaEquivalent = 0;
        for (GreedyMesher.GreedyQuad quad : merged) {
            List<GreedyFaceLayerCache.FaceAppearance> layers = GreedyFaceLayerCache.resolve(quad.state(), quad.face());
            int blockFaces = quad.width() * quad.height();
            boolean isWater = quad.state().is(Blocks.WATER);
            TerrainBuilder builder = isWater ? translucent : solid;
            QuadFacing facing = (!isWater && backFaceCulling)
                    ? QuadFacing.fromDirection(quad.face())
                    : QuadFacing.UNDEFINED;
            float top = GreedyLighting.waterSurfaceTop(world, sectionCache, quad.state(),
                    baseX + quad.x(), baseY + quad.y(), baseZ + quad.z(), work.scratchTintPos);
            for (GreedyFaceLayerCache.FaceAppearance layer : layers) {
                if (layer.supportsMergedShader()) {
                    emittedQuads += emitMergedQuad(builder, facing, quad, top,
                            layer.sprite().getU0(), layer.sprite().getU1(),
                            layer.sprite().getV0(), layer.sprite().getV1(),
                            layer.tinted(), layer.tintIndex(), world, baseX, baseY, baseZ, work,
                            layer.spriteWidth(), visibleFaces[quad.face().ordinal()]);
                } else {
                    emittedQuads += emitVulkanTiledQuad(builder, facing, quad, top,
                            layer.sprite().getU0(), layer.sprite().getU1(),
                            layer.sprite().getV0(), layer.sprite().getV1(),
                            layer.tinted(), layer.tintIndex(), world, baseX, baseY, baseZ, work, false);
                }
                TextureAtlasSprite emissive = layer.emissive();
                if (emissive != null) {
                    if (layer.emissiveSupportsMergedShader()) {
                        emittedQuads += emitMergedVulkanEmissiveQuad(builder, facing, quad, top,
                                emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                emissive.contents().width(), work);
                    } else {
                        emittedQuads += emitVulkanTiledQuad(builder, facing, quad, top,
                                emissive.getU0(), emissive.getU1(), emissive.getV0(), emissive.getV1(),
                                false, -1, world, baseX, baseY, baseZ, work, true);
                    }
                }
                vanillaEquivalent += blockFaces;
            }
            if (captureDebug) {
                debugQuads.add(greedyMeshing$toDebugQuad(quad, top, baseX, baseY, baseZ));
            }
        }
        GreedyPerformanceStats.onGreedySectionBuilt(work.eligibleCount(), merged.size(), emittedQuads, vanillaEquivalent);
        GreedyPerformanceStats.recordBuildNanos(System.nanoTime() - greedyBuildStartNanos);
        GreedyPerformanceStats.setSectionGeometry(work.sectionKey(), emittedQuads, vanillaEquivalent);
        if (captureDebug) {
            GreedyDebugStore.setSectionQuads(work.sectionKey(), debugQuads);
        }
    }

    /** Max sub-quad size for lighting subdivision (blocks). */
    @Unique
    private static final int GREEDY_MESHING$LIGHT_STEP = 4;

    /** Emits one ordinary Vulkan terrain quad per block tile, preserving arbitrary sprite UVs. */
    @Unique
    private static int emitVulkanTiledQuad(
            TerrainBuilder builder, QuadFacing facing, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            boolean applyTint, int tintIndex, BlockAndTintGetter world,
            int baseX, int baseY, int baseZ,
            GreedyVulkanWorkState work, boolean fullbright
    ) {
        TerrainBufferBuilder consumer = builder.getBufferBuilder(facing.ordinal());
        float[] c = work.scratchCorners;
        fillCorners(c, quad.face(), quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), top);
        boolean flipV = quad.face().getAxis().isHorizontal();
        float tv0 = flipV ? v1 : v0, tv1 = flipV ? v0 : v1;
        BlockColors colors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        int count = 0;
        for (int tv = 0; tv < quad.height(); tv++) {
            for (int tu = 0; tu < quad.width(); tu++) {
                float fu0 = (float) tu / quad.width(), fu1 = (float) (tu + 1) / quad.width();
                float fv0 = (float) tv / quad.height(), fv1 = (float) (tv + 1) / quad.height();
                float x00 = interpolate(c, fu0, fv0, 0), y00 = interpolate(c, fu0, fv0, 1), z00 = interpolate(c, fu0, fv0, 2);
                float x10 = interpolate(c, fu1, fv0, 0), y10 = interpolate(c, fu1, fv0, 1), z10 = interpolate(c, fu1, fv0, 2);
                float x11 = interpolate(c, fu1, fv1, 0), y11 = interpolate(c, fu1, fv1, 1), z11 = interpolate(c, fu1, fv1, 2);
                float x01 = interpolate(c, fu0, fv1, 0), y01 = interpolate(c, fu0, fv1, 1), z01 = interpolate(c, fu0, fv1, 2);
                int wx = baseX + (int) Math.floor(interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 0));
                int wy = baseY + (int) Math.floor(interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 1));
                int wz = baseZ + (int) Math.floor(interpolate(c, fu0 + 0.001f, fv0 + 0.001f, 2));
                if (fullbright) {
                    java.util.Arrays.fill(work.scratchLighting.brightness, 1.0f);
                    java.util.Arrays.fill(work.scratchLighting.lightmap, 0xF000F0);
                } else {
                    GreedyLighting.computeTileLighting(world, quad.state(), quad.face(), wx, wy, wz, work.scratchLighting);
                }
                int tint = applyTint ? GreedyLighting.tintColorForTile(quad.state(), world, wx, wy, wz, work.scratchTintPos, colors, tintIndex) : 0xFFFFFF;
                float tr = ((tint >> 16) & 0xFF) / 255.0f;
                float tg = ((tint >> 8) & 0xFF) / 255.0f;
                float tb = (tint & 0xFF) / 255.0f;
                float[] px = {x00, x10, x11, x01}, py = {y00, y10, y11, y01}, pz = {z00, z10, z11, z01};
                float[] pu = {u0, u1, u1, u0}, pv = {tv0, tv0, tv1, tv1};
                if (fullbright) {
                    for (int i = 0; i < 4; i++) {
                        // Keep the emissive companion in front of the base face at long range.
                        px[i] += quad.face().getStepX() * 0.05f;
                        py[i] += quad.face().getStepY() * 0.05f;
                        pz[i] += quad.face().getStepZ() * 0.05f;
                    }
                }
                consumer.ensureCapacity();
                for (int i = 0; i < 4; i++) {
                    float br = work.scratchLighting.brightness[i];
                    int argb = 0xFF000000
                            | ((int) (br * tr * 255.0f) << 16)
                            | ((int) (br * tg * 255.0f) << 8)
                            | (int) (br * tb * 255.0f);
                    consumer.vertex(px[i], py[i], pz[i], ColorUtil.ARGB.toRGBA(argb), pu[i], pv[i], work.scratchLighting.lightmap[i], 0);
                }
                count++;
            }
        }
        return count;
    }

    @Unique
    private static float interpolate(float[] c, float fu, float fv, int axis) {
        float bottom = c[axis] + (c[3 + axis] - c[axis]) * fu;
        float top = c[9 + axis] + (c[6 + axis] - c[9 + axis]) * fu;
        return bottom + (top - bottom) * fv;
    }

    @Unique
    private static int emitMergedQuad(
            TerrainBuilder builder, QuadFacing facing, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            boolean applyTint, int tintIndex, BlockAndTintGetter world,
            int baseX, int baseY, int baseZ,
            GreedyVulkanWorkState work,
            int spriteSize,
            BitSet visible
    ) {
        TerrainBufferBuilder consumer = builder.getBufferBuilder(facing.ordinal());

        int W = quad.width(), H = quad.height();
        if (W == 1 && H == 1) {
            emitVulkanSubQuad(consumer, quad, top, 0, 0, 1, 1, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, world, baseX, baseY, baseZ, work, spriteSize, 0);
            return 1;
        }
        int skirtMask = greedyMeshing$computeSkirtMask(visible, quad.face(), quad.x(), quad.y(), quad.z(), W, H);
        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        if (GreedyLighting.isUniformQuad(world, quad, baseX, baseY, baseZ, GREEDY_MESHING$LIGHT_STEP,
                applyTint, tintIndex, blockColors, work.scratchTintPos, work.scratchLighting)) {
            emitVulkanSubQuad(consumer, quad, top, 0, 0, W, H, W, H, u0, u1, v0, v1,
                    applyTint, tintIndex, world, baseX, baseY, baseZ, work, spriteSize, skirtMask);
            return 1;
        }
        int count = 0;
        for (int sv = 0; sv < H; sv += GREEDY_MESHING$LIGHT_STEP) {
            int sh = Math.min(GREEDY_MESHING$LIGHT_STEP, H - sv);
            for (int su = 0; su < W; su += GREEDY_MESHING$LIGHT_STEP) {
                int sw = Math.min(GREEDY_MESHING$LIGHT_STEP, W - su);
                emitVulkanSubQuad(consumer, quad, top, su, sv, sw, sh, W, H, u0, u1, v0, v1,
                        applyTint, tintIndex, world, baseX, baseY, baseZ, work, spriteSize, skirtMask);
                count++;
            }
        }
        return count;
    }

    @Unique
    private static int emitMergedVulkanEmissiveQuad(
            TerrainBuilder builder, QuadFacing facing, GreedyMesher.GreedyQuad quad, float top,
            float u0, float u1, float v0, float v1,
            int spriteSize, GreedyVulkanWorkState work
    ) {
        TerrainBufferBuilder consumer = builder.getBufferBuilder(facing.ordinal());
        Direction face = quad.face();
        float[] c = work.scratchCorners;
        fillCorners(c, face, quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), top);
        float ox = face.getStepX() * 0.05f, oy = face.getStepY() * 0.05f, oz = face.getStepZ() * 0.05f;
        boolean flipV = face.getAxis().isHorizontal();
        float vv0 = flipV ? v1 : v0, vv1 = flipV ? v0 : v1;
        float cu = (u0 + u1) * 0.5f, cv = (vv0 + vv1) * 0.5f;
        int argb = ((int) (GreedySpriteSupport.mergedFaceAlpha(face, spriteSize) * 255.0f) << 24) | 0x00FFFFFF;
        int rgba = ColorUtil.ARGB.toRGBA(argb);
        consumer.ensureCapacity();
        for (int i = 0; i < 4; i++) {
            int ci = i * 3;
            consumer.vertex(c[ci] + ox, c[ci + 1] + oy, c[ci + 2] + oz, rgba, cu, cv, 0xF000F0, 0);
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

    // (uSide, vSide) per corner index, matching the fillCorners winding below: +1 means the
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
    private static void emitVulkanSubQuad(
            TerrainBufferBuilder consumer, GreedyMesher.GreedyQuad quad, float top,
            int offU, int offV, int subW, int subH, int fullW, int fullH,
            float u0, float u1, float v0, float v1,
            boolean applyTint, int tintIndex, BlockAndTintGetter world,
            int baseX, int baseY, int baseZ,
            GreedyVulkanWorkState work,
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
        BlockPos.MutableBlockPos tintPos = work.scratchTintPos;
        fillCorners(c, face, sx, sy, sz, subW, subH, top);
        boolean fullAO = subW == 1 && subH == 1 && fullW == 1 && fullH == 1;
        if (!fullAO && GreedyRuntimeState.requiresCrackSafeSubdivision()) {
            greedyMeshing$skirtCorners(c, face,
                    offU == 0 && (skirtMask & 1) != 0,
                    offU + subW == fullW && (skirtMask & 2) != 0,
                    offV == 0 && (skirtMask & 4) != 0,
                    offV + subH == fullH && (skirtMask & 8) != 0);
        }

        BlockColors blockColors = applyTint ? Minecraft.getInstance().getBlockColors() : null;
        GreedyLighting.Scratch lighting = work.scratchLighting;
        int[][] cb = work.scratchCornerBlocks;
        cornerBlockPositionsInto(face, sx, sy, sz, subW, subH, baseX, baseY, baseZ, cb);
        float[] brightness = work.scratchBrightness;
        int[] lightmap = work.scratchLightmap;
        float[] tintR = work.scratchTintR, tintG = work.scratchTintG, tintB = work.scratchTintB;

        GreedyLighting.computeSubQuadLightingAndTint(
                world, quad.state(), face, subW, subH, cb,
                applyTint, tintIndex, blockColors, tintPos, lighting,
                brightness, lightmap, tintR, tintG, tintB
        );

        // UV = sprite centre; the shader reconstructs per-block UVs from fract(position) + this centre.
        boolean flipV = face.getAxis().isHorizontal();
        float vv0 = flipV ? v1 : v0, vv1 = flipV ? v0 : v1;
        float cu = (u0 + u1) * 0.5f, cv = (vv0 + vv1) * 0.5f;
        int aByte = (int) (GreedySpriteSupport.mergedFaceAlpha(face, spriteSize) * 255.0f) << 24;
        consumer.ensureCapacity();
        for (int i = 0; i < 4; i++) {
            int ci = i * 3;
            float br = brightness[i];
            int argb = aByte
                    | ((int) (br * tintR[i] * 255.0f) << 16)
                    | ((int) (br * tintG[i] * 255.0f) << 8)
                    | (int) (br * tintB[i] * 255.0f);
            consumer.vertex(c[ci], c[ci + 1], c[ci + 2], ColorUtil.ARGB.toRGBA(argb), cu, cv, lightmap[i], 0);
        }
    }

    /** World-space block position of each of the 4 corners (matches Sodium path corner ordering). */
    @Unique
    private static void cornerBlockPositionsInto(Direction face, int qx, int qy, int qz, int w, int h, int baseX, int baseY, int baseZ, int[][] cb) {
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

    /** World-space outline of a whole merged quad (not the lighting-subdivided sub-quads) for the
     *  wireframe overlay. Uses the same corner layout as the emit path so the outline matches. */
    @Unique
    private static GreedyDebugStore.DebugQuad greedyMeshing$toDebugQuad(
            GreedyMesher.GreedyQuad quad, float top, int baseX, int baseY, int baseZ
    ) {
        float[] c = new float[12];
        fillCorners(c, quad.face(), quad.x(), quad.y(), quad.z(), quad.width(), quad.height(), top);
        return new GreedyDebugStore.DebugQuad(
                c[0] + baseX, c[1] + baseY, c[2] + baseZ,
                c[3] + baseX, c[4] + baseY, c[5] + baseZ,
                c[6] + baseX, c[7] + baseY, c[8] + baseZ,
                c[9] + baseX, c[10] + baseY, c[11] + baseZ
        );
    }

    @Unique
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
}
//?}
