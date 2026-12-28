package hi.sierra.greedy_meshing.client.vulkan;

//? if VULKANMOD {
import net.vulkanmod.render.chunk.build.thread.BuilderResources;
import net.minecraft.core.BlockPos;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.BlockAndTintGetter;
*///?} else {
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.world.level.block.state.BlockState;
import hi.sierra.greedy_meshing.GreedyConfig;
import hi.sierra.greedy_meshing.GreedyMesher;
import hi.sierra.greedy_meshing.client.GreedyLighting;
import hi.sierra.greedy_meshing.client.GreedyRuntimeState;

import java.util.Arrays;

/**
 * Per-thread scratch + capture state for the VulkanMod greedy-meshing path.
 * Mirrors {@link hi.sierra.greedy_meshing.client.sodium.GreedySodiumWorkState} but targets
 * VulkanMod's chunk-build pipeline (BuildTask / BuilderResources / TerrainBufferBuilder).
 */
public final class GreedyVulkanWorkState {
    private static final int CELLS = GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE;
    private final BlockState[] sectionStates = new BlockState[CELLS];
    private final int[][] faceMergeKeys = new int[6][CELLS];
    private final int[] eligibleIndices = new int[CELLS];

    private BuilderResources resources;
    private BlockAndTintGetter world;
    private int baseX;
    private int baseY;
    private int baseZ;
    private boolean hasOrigin;
    // Decided once per build (see GreedyVanillaWorkState.greedyActive) so every hook agrees.
    private boolean greedyActive;
    private long sectionKey = Long.MIN_VALUE;
    private int eligibleCount;
    private boolean captureDebug;
    private boolean emitted;
    private BlockState lastVerdictState;
    private boolean lastVerdict;

    // Pre-allocated scratch to keep the emit hot path allocation-free (one per worker thread).
    public final float[] scratchCorners = new float[12];
    public final GreedyLighting.Scratch scratchLighting = new GreedyLighting.Scratch();
    public final BlockPos.MutableBlockPos scratchTintPos = new BlockPos.MutableBlockPos();
    public final int[][] scratchCornerBlocks = new int[4][3];
    public final float[] scratchBrightness = new float[4];
    public final int[] scratchLightmap = new int[4];
    public final float[] scratchTintR = new float[4];
    public final float[] scratchTintG = new float[4];
    public final float[] scratchTintB = new float[4];

    public void reset(BuilderResources resources) {
        clearTouchedStates();
        this.resources = resources;
        this.world = null;
        this.hasOrigin = false;
        this.greedyActive = GreedyRuntimeState.isRuntimeGreedyActive();
        this.sectionKey = Long.MIN_VALUE;
        this.emitted = false;
        this.captureDebug = GreedyConfig.debugWireframe() || GreedyConfig.debugTrianglesHud() || GreedyConfig.debugComparison();
        this.lastVerdictState = null;
    }

    /** Keeps the reusable arrays on the worker thread while dropping per-build references. */
    public void release() {
        clearTouchedStates();
        this.resources = null;
        this.world = null;
        this.hasOrigin = false;
        this.lastVerdictState = null;
        this.scratchLighting.cache = null;
    }

    private void clearTouchedStates() {
        int count = this.eligibleCount;
        if (count > 0) {
            BlockState[] states = this.sectionStates;
            int[] indices = this.eligibleIndices;
            for (int i = 0; i < count; i++) {
                states[indices[i]] = null;
            }
            this.eligibleCount = 0;
        }
    }

    public boolean hasVerdictFor(BlockState state) {
        return state == lastVerdictState && lastVerdictState != null;
    }

    public boolean lastVerdictFor(BlockState state) {
        return state == lastVerdictState && lastVerdictState != null && lastVerdict;
    }

    public void rememberVerdict(BlockState state, boolean verdict) {
        this.lastVerdictState = state;
        this.lastVerdict = verdict;
    }

    /** True once the greedy emit has run for this compile. VulkanMod calls {@code endDrawing()} once
     *  per render type inside a loop, and our emit injects on that call site, so without this guard the
     *  emit (and its merged geometry) would be appended once per render type — duplicating it. */
    public boolean hasEmitted() {
        return emitted;
    }

    public void markEmitted() {
        this.emitted = true;
    }

    public BlockState[] sectionStates() {
        return sectionStates;
    }

    public int[][] faceMergeKeys() {
        return faceMergeKeys;
    }

    public int[] eligibleIndices() {
        return eligibleIndices;
    }

    public void addEligible(int idx, BlockState state) {
        if (sectionStates[idx] == null) {
            eligibleIndices[eligibleCount++] = idx;
        }
        sectionStates[idx] = state;
    }

    public BuilderResources resources() {
        return resources;
    }

    public BlockAndTintGetter world() {
        return world;
    }

    public void world(BlockAndTintGetter world) {
        this.world = world;
    }

    public boolean hasOrigin() {
        return hasOrigin;
    }

    public int baseX() {
        return baseX;
    }

    public int baseY() {
        return baseY;
    }

    public int baseZ() {
        return baseZ;
    }

    public void setOrigin(int originX, int originY, int originZ, long sectionKey) {
        this.baseX = originX;
        this.baseY = originY;
        this.baseZ = originZ;
        this.hasOrigin = true;
        this.sectionKey = sectionKey;
        this.greedyActive = GreedyRuntimeState.isRuntimeGreedyActive(originX >> 4, originZ >> 4);
    }

    public boolean greedyActive() {
        return greedyActive;
    }

    public long sectionKey() {
        return sectionKey;
    }

    public int eligibleCount() {
        return eligibleCount;
    }

    public boolean captureDebug() {
        return captureDebug;
    }
}
//?}
