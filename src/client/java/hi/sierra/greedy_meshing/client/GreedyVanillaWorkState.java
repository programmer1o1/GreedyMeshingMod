package hi.sierra.greedy_meshing.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import hi.sierra.greedy_meshing.GreedyMesher;

import java.util.Arrays;
import java.util.BitSet;

public final class GreedyVanillaWorkState {
    private static final int CELLS = GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE * GreedyMesher.SECTION_SIZE;
    private final BlockState[] sectionStates = new BlockState[CELLS];
    private final BitSet[] visibleFaces = GreedyMesher.createFaceMaskArray();
    private final int[][] faceMergeKeys = new int[6][CELLS];
    private final int[] eligibleIndices = new int[CELLS];
    private int baseX, baseY, baseZ;
    private int eligibleCount;
    private boolean initialized;
    // Decided once per compile: the player can cross a chunk boundary mid-build, and re-evaluating
    // the min-merge-distance check per call could suppress blocks for merging, then skip the emit.
    private boolean greedyActive;
    // One-entry memo for per-block eligibility verdict.
    private BlockState lastVerdictState;
    private boolean lastVerdict;

    // Pre-allocated scratch objects for emitGreedyQuad to avoid per-call allocation
    public final float[] scratchCorners = new float[12];
    public final GreedyLighting.Scratch scratchLighting = new GreedyLighting.Scratch();
    public final BlockPos.MutableBlockPos scratchTintPos = new BlockPos.MutableBlockPos();
    public final int[][] scratchCornerBlocks = new int[4][3];
    public final float[] scratchBrightness = new float[4];
    public final int[] scratchLightmap = new int[4];
    public final float[] scratchTintR = new float[4];
    public final float[] scratchTintG = new float[4];
    public final float[] scratchTintB = new float[4];
    //? if >=26.4 {
    /*public final GreedySectionQuadConsumer quadConsumer = new GreedySectionQuadConsumer();
    *///?}

    public void reset(SectionPos sectionPos) {
        clearTouchedStates();
        baseX = sectionPos.minBlockX();
        baseY = sectionPos.minBlockY();
        baseZ = sectionPos.minBlockZ();
        initialized = true;
        greedyActive = GreedyRuntimeState.isRuntimeGreedyActive(sectionPos.x(), sectionPos.z());
        lastVerdictState = null;
    }

    /** Keeps the reusable arrays on the worker thread while dropping per-build references. */
    public void release() {
        clearTouchedStates();
        initialized = false;
        lastVerdictState = null;
        scratchLighting.cache = null;
        //? if >=26.4 {
        /*quadConsumer.release();
        *///?}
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

    public boolean initialized() { return initialized; }
    public boolean greedyActive() { return greedyActive; }
    public int baseX() { return baseX; }
    public int baseY() { return baseY; }
    public int baseZ() { return baseZ; }
    public BlockState[] sectionStates() { return sectionStates; }
    public BitSet[] visibleFaces() { return visibleFaces; }
    public int eligibleCount() { return eligibleCount; }
    public int[][] faceMergeKeys() { return faceMergeKeys; }
    public int[] eligibleIndices() { return eligibleIndices; }

    public void addEligible(int idx, BlockState state) {
        if (sectionStates[idx] == null) {
            eligibleIndices[eligibleCount] = idx;
            eligibleCount++;
        }
        sectionStates[idx] = state;
    }
}
