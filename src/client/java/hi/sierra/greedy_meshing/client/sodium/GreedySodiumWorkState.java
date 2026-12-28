package hi.sierra.greedy_meshing.client.sodium;

//? if SODIUM {
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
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
import hi.sierra.greedy_meshing.client.GreedySectionCache;

import java.util.Arrays;

public final class GreedySodiumWorkState {
    private static final int CELLS = GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE;
    private final BlockState[] sectionStates = new BlockState[CELLS];
    private final int[][] faceMergeKeys = new int[6][CELLS];
    private final int[] eligibleIndices = new int[CELLS];
    private ChunkBuildContext buildContext;
    private BlockAndTintGetter world;
    private BlockRenderer blockRenderer;
    private int baseX;
    private int baseY;
    private int baseZ;
    private boolean hasOrigin;
    // Decided once per build (see GreedyVanillaWorkState.greedyActive) so every hook agrees.
    private boolean greedyActive;
    private long sectionKey = Long.MIN_VALUE;
    private int eligibleCount;
    private boolean captureDebug;
    // One-entry memo for the per-block eligibility verdict: neighbouring blocks are very often the
    // same state, and the verdict is a per-state constant (both lookups ignore the position).
    private BlockState lastVerdictState;
    private boolean lastVerdict;

    // Pre-allocated scratch objects for emitMergedQuad / emitTiledQuads to avoid per-call allocation
    public final float[] scratchCorners = new float[12];
    public final GreedyLighting.Scratch scratchLighting = new GreedyLighting.Scratch();
    public final BlockPos.MutableBlockPos scratchTintPos = new BlockPos.MutableBlockPos();
    public final GreedySectionCache sectionCache = new GreedySectionCache();
    public final int[][] scratchCornerBlocks = new int[4][3];
    public final float[] scratchBrightness = new float[4];
    public final int[] scratchLightmap = new int[4];
    public final float[] scratchTintR = new float[4];
    public final float[] scratchTintG = new float[4];
    public final float[] scratchTintB = new float[4];

    public void reset(ChunkBuildContext context, int originX, int originY, int originZ, long sectionKey) {
        clearTouchedStates();
        this.buildContext = context;
        this.world = null;
        this.blockRenderer = null;
        this.baseX = originX;
        this.baseY = originY;
        this.baseZ = originZ;
        this.hasOrigin = true;
        this.greedyActive = GreedyRuntimeState.isRuntimeGreedyActive(originX >> 4, originZ >> 4);
        this.sectionKey = sectionKey;
        this.eligibleCount = 0;
        this.captureDebug = GreedyConfig.debugWireframe() || GreedyConfig.debugTrianglesHud() || GreedyConfig.debugComparison();
        this.lastVerdictState = null;
    }

    /**
     * Called when a section build finishes. The state object is kept on its worker thread (it holds
     * reusable arrays that used to be reallocated for every section), so only the references into
     * the finished build are dropped here.
     */
    public void release() {
        clearTouchedStates();
        this.buildContext = null;
        this.world = null;
        this.blockRenderer = null;
        this.hasOrigin = false;
        this.lastVerdictState = null;
        this.sectionCache.end();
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

    public boolean lastVerdictFor(BlockState state) {
        return state == lastVerdictState && lastVerdictState != null && lastVerdict;
    }

    public boolean hasVerdictFor(BlockState state) {
        return state == lastVerdictState && lastVerdictState != null;
    }

    public void rememberVerdict(BlockState state, boolean verdict) {
        this.lastVerdictState = state;
        this.lastVerdict = verdict;
    }

    public BlockState[] sectionStates() {
        return sectionStates;
    }

    public ChunkBuildContext buildContext() {
        return buildContext;
    }

    public BlockAndTintGetter world() {
        return world;
    }

    public void world(BlockAndTintGetter world) {
        this.world = world;
    }

    public BlockRenderer blockRenderer() {
        return blockRenderer;
    }

    public void blockRenderer(BlockRenderer blockRenderer) {
        this.blockRenderer = blockRenderer;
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

    public boolean greedyActive() {
        return greedyActive;
    }

    public long sectionKey() {
        return sectionKey;
    }

    public int eligibleCount() {
        return eligibleCount;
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

    public boolean captureDebug() {
        return captureDebug;
    }

    public int[][] faceMergeKeys() {
        return faceMergeKeys;
    }
}
//?}
