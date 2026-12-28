package hi.sierra.greedy_meshing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//? if UNOBFUSCATED {
/*import net.minecraft.client.renderer.block.BlockAndTintGetter;
*///?} else {
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import hi.sierra.greedy_meshing.GreedyConfig;
import hi.sierra.greedy_meshing.GreedyMesher;

import java.util.Arrays;

public final class GreedyLighting {
    private GreedyLighting() {
    }

    //? if >=26.2 {
    /*// BlockModelLighter keeps mutable per-call scratch state (its own MutableBlockPos), so each
    // chunk-builder thread needs its own instance — mirrors the vanilla ThreadLocal<Cache> inside it.
    private static final ThreadLocal<net.minecraft.client.renderer.block.BlockModelLighter> LIGHTER =
            ThreadLocal.withInitial(net.minecraft.client.renderer.block.BlockModelLighter::new);
    *///?}

    public static void computeTileLighting(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int worldX,
            int worldY,
            int worldZ,
            Scratch scratch
    ) {
        // Water never gets vanilla's opaque-block 4-corner AO blending — that path samples
        // neighbor occlusion (isViewBlocking/getLightBlock) and diagonal corners assuming solid-cube
        // semantics that don't apply to a merged fluid surface, and was never exercised by this mod
        // for fluids before (only opaque blocks used it). Flat per-face lighting matches how vanilla
        // actually lights water (no per-corner AO) and sidesteps that entirely-untested-for-water path.
        if (!useSmoothLighting(state) || state.is(Blocks.WATER)) {
            fillFlatLighting(world, state, face, worldX, worldY, worldZ, scratch);
            return;
        }

        Direction corner0;
        Direction corner1;
        Direction corner2;
        Direction corner3;
        switch (face) {
            case DOWN -> {
                corner0 = Direction.WEST;
                corner1 = Direction.EAST;
                corner2 = Direction.NORTH;
                corner3 = Direction.SOUTH;
            }
            case UP -> {
                corner0 = Direction.EAST;
                corner1 = Direction.WEST;
                corner2 = Direction.NORTH;
                corner3 = Direction.SOUTH;
            }
            case NORTH -> {
                corner0 = Direction.UP;
                corner1 = Direction.DOWN;
                corner2 = Direction.EAST;
                corner3 = Direction.WEST;
            }
            case SOUTH -> {
                corner0 = Direction.WEST;
                corner1 = Direction.EAST;
                corner2 = Direction.DOWN;
                corner3 = Direction.UP;
            }
            case WEST -> {
                corner0 = Direction.UP;
                corner1 = Direction.DOWN;
                corner2 = Direction.NORTH;
                corner3 = Direction.SOUTH;
            }
            case EAST -> {
                corner0 = Direction.DOWN;
                corner1 = Direction.UP;
                corner2 = Direction.NORTH;
                corner3 = Direction.SOUTH;
            }
            default -> throw new IllegalStateException("Unexpected face: " + face);
        }

        int faceX = worldX + face.getStepX();
        int faceY = worldY + face.getStepY();
        int faceZ = worldZ + face.getStepZ();

        int c0x = faceX + corner0.getStepX();
        int c0y = faceY + corner0.getStepY();
        int c0z = faceZ + corner0.getStepZ();
        int c1x = faceX + corner1.getStepX();
        int c1y = faceY + corner1.getStepY();
        int c1z = faceZ + corner1.getStepZ();
        int c2x = faceX + corner2.getStepX();
        int c2y = faceY + corner2.getStepY();
        int c2z = faceZ + corner2.getStepZ();
        int c3x = faceX + corner3.getStepX();
        int c3y = faceY + corner3.getStepY();
        int c3z = faceZ + corner3.getStepZ();

        BlockPos.MutableBlockPos samplePos = scratch.mutablePos;

        BlockState state0 = sampleState(world, scratch, samplePos, c0x, c0y, c0z);
        int i = sampleLight(world, scratch, samplePos, state0, c0x, c0y, c0z);
        float f = state0.getShadeBrightness(world, samplePos);

        BlockState state1 = sampleState(world, scratch, samplePos, c1x, c1y, c1z);
        int j = sampleLight(world, scratch, samplePos, state1, c1x, c1y, c1z);
        float g = state1.getShadeBrightness(world, samplePos);

        BlockState state2 = sampleState(world, scratch, samplePos, c2x, c2y, c2z);
        int k = sampleLight(world, scratch, samplePos, state2, c2x, c2y, c2z);
        float h = state2.getShadeBrightness(world, samplePos);

        BlockState state3 = sampleState(world, scratch, samplePos, c3x, c3y, c3z);
        int l = sampleLight(world, scratch, samplePos, state3, c3x, c3y, c3z);
        float m = state3.getShadeBrightness(world, samplePos);

        int fsx = face.getStepX();
        int fsy = face.getStepY();
        int fsz = face.getStepZ();
        boolean open0 = isOpenAt(world, scratch, samplePos, c0x + fsx, c0y + fsy, c0z + fsz);
        boolean open1 = isOpenAt(world, scratch, samplePos, c1x + fsx, c1y + fsy, c1z + fsz);
        boolean open2 = isOpenAt(world, scratch, samplePos, c2x + fsx, c2y + fsy, c2z + fsz);
        boolean open3 = isOpenAt(world, scratch, samplePos, c3x + fsx, c3y + fsy, c3z + fsz);

        float n;
        int o;
        if (!open2 && !open0) {
            n = f;
            o = i;
        } else {
            int dx = c0x + corner2.getStepX();
            int dy = c0y + corner2.getStepY();
            int dz = c0z + corner2.getStepZ();
            BlockState diagonalState = sampleState(world, scratch, samplePos, dx, dy, dz);
            n = diagonalState.getShadeBrightness(world, samplePos);
            o = sampleLight(world, scratch, samplePos, diagonalState, dx, dy, dz);
        }

        float p;
        int q;
        if (!open3 && !open0) {
            p = f;
            q = i;
        } else {
            int dx = c0x + corner3.getStepX();
            int dy = c0y + corner3.getStepY();
            int dz = c0z + corner3.getStepZ();
            BlockState diagonalState = sampleState(world, scratch, samplePos, dx, dy, dz);
            p = diagonalState.getShadeBrightness(world, samplePos);
            q = sampleLight(world, scratch, samplePos, diagonalState, dx, dy, dz);
        }

        float r;
        int s;
        if (!open2 && !open1) {
            r = f;
            s = i;
        } else {
            int dx = c1x + corner2.getStepX();
            int dy = c1y + corner2.getStepY();
            int dz = c1z + corner2.getStepZ();
            BlockState diagonalState = sampleState(world, scratch, samplePos, dx, dy, dz);
            r = diagonalState.getShadeBrightness(world, samplePos);
            s = sampleLight(world, scratch, samplePos, diagonalState, dx, dy, dz);
        }

        float t;
        int u;
        if (!open3 && !open1) {
            t = f;
            u = i;
        } else {
            int dx = c1x + corner3.getStepX();
            int dy = c1y + corner3.getStepY();
            int dz = c1z + corner3.getStepZ();
            BlockState diagonalState = sampleState(world, scratch, samplePos, dx, dy, dz);
            t = diagonalState.getShadeBrightness(world, samplePos);
            u = sampleLight(world, scratch, samplePos, diagonalState, dx, dy, dz);
        }

        BlockState faceState = sampleState(world, scratch, samplePos, faceX, faceY, faceZ);
        int v = sampleLight(world, scratch, samplePos, faceState, faceX, faceY, faceZ);
        float w = faceState.getShadeBrightness(world, samplePos);

        float ao0 = (m + f + p + w) * 0.25F;
        float ao1 = (h + f + n + w) * 0.25F;
        float ao2 = (h + g + r + w) * 0.25F;
        float ao3 = (m + g + t + w) * 0.25F;

        int light0 = blend(l, i, q, v);
        int light1 = blend(k, i, o, v);
        int light2 = blend(k, j, s, v);
        int light3 = blend(l, j, u, v);

        // Match vanilla remap first, then shift once to our fixed vertex order.
        float c0;
        float c1;
        float c2;
        float c3;
        int lm0;
        int lm1;
        int lm2;
        int lm3;
        switch (face) {
            case DOWN, SOUTH -> {
                c0 = ao0;
                c1 = ao1;
                c2 = ao2;
                c3 = ao3;
                lm0 = light0;
                lm1 = light1;
                lm2 = light2;
                lm3 = light3;
            }
            case UP -> {
                c0 = ao2;
                c1 = ao3;
                c2 = ao0;
                c3 = ao1;
                lm0 = light2;
                lm1 = light3;
                lm2 = light0;
                lm3 = light1;
            }
            case NORTH, WEST -> {
                c0 = ao1;
                c1 = ao2;
                c2 = ao3;
                c3 = ao0;
                lm0 = light1;
                lm1 = light2;
                lm2 = light3;
                lm3 = light0;
            }
            case EAST -> {
                c0 = ao3;
                c1 = ao0;
                c2 = ao1;
                c3 = ao2;
                lm0 = light3;
                lm1 = light0;
                lm2 = light1;
                lm3 = light2;
            }
            default -> throw new IllegalStateException("Unexpected face: " + face);
        }

        //? if UNOBFUSCATED {
        /*float shade = scratch.applyDirectionalShade ? world.cardinalLighting().byFace(face) : 1.0f;
        *///?} else {
        float shade = world.getShade(face, scratch.applyDirectionalShade);
        //?}
        scratch.brightness[0] = c1 * shade;
        scratch.brightness[1] = c2 * shade;
        scratch.brightness[2] = c3 * shade;
        scratch.brightness[3] = c0 * shade;
        scratch.lightmap[0] = lm1;
        scratch.lightmap[1] = lm2;
        scratch.lightmap[2] = lm3;
        scratch.lightmap[3] = lm0;
    }

    /**
     * Maps (face.ordinal(), vertexIndex 0..3) to which AO corner (0..3) of {@link #computeTileLighting}
     * supplies that vertex's smooth brightness and blended lightmap.
     */
    private static final int[][] AO_CORNER_FOR_VERTEX = {
            { 1, 2, 3, 0 }, // DOWN
            { 3, 0, 1, 2 }, // UP
            { 2, 3, 0, 1 }, // NORTH
            { 1, 2, 3, 0 }, // SOUTH
            { 2, 3, 0, 1 }, // WEST
            { 0, 1, 2, 3 }, // EAST
    };

    /**
     * Computes smooth (or flat) lighting for a single vertex corner {@code vertexIndex} (0..3) of the
     * block at {@code (worldX, worldY, worldZ)}, writing the result into {@code outBrightness[vertexIndex]}
     * and {@code outLightmap[vertexIndex]}. Samples only the 4 cells needed for that corner rather than
     * all 9 cells of the face, giving bit-identical output to {@link #computeTileLighting}.
     */
    public static void computeSingleCornerLighting(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int worldX,
            int worldY,
            int worldZ,
            int vertexIndex,
            Scratch scratch,
            float[] outBrightness,
            int[] outLightmap
    ) {
        if (!useSmoothLighting(state) || state.is(Blocks.WATER)) {
            int sx, sy, sz;
            if (state.getLightEmission() > 0) {
                sx = worldX; sy = worldY; sz = worldZ;
            } else {
                sx = worldX + face.getStepX(); sy = worldY + face.getStepY(); sz = worldZ + face.getStepZ();
            }
            BlockPos.MutableBlockPos samplePos = scratch.mutablePos;
            BlockState faceState = sampleState(world, scratch, samplePos, sx, sy, sz);
            int packedLight = sampleLight(world, scratch, samplePos, faceState, sx, sy, sz);
            //? if UNOBFUSCATED {
            /*float shade = scratch.applyDirectionalShade ? world.cardinalLighting().byFace(face) : 1.0f;
            *///?} else {
            float shade = world.getShade(face, scratch.applyDirectionalShade);
            //?}
            outBrightness[vertexIndex] = shade;
            outLightmap[vertexIndex] = packedLight;
            return;
        }

        Direction corner0, corner1, corner2, corner3;
        switch (face) {
            case DOWN  -> { corner0 = Direction.WEST;  corner1 = Direction.EAST;  corner2 = Direction.NORTH; corner3 = Direction.SOUTH; }
            case UP    -> { corner0 = Direction.EAST;  corner1 = Direction.WEST;  corner2 = Direction.NORTH; corner3 = Direction.SOUTH; }
            case NORTH -> { corner0 = Direction.UP;    corner1 = Direction.DOWN;  corner2 = Direction.EAST;  corner3 = Direction.WEST;  }
            case SOUTH -> { corner0 = Direction.WEST;  corner1 = Direction.EAST;  corner2 = Direction.DOWN;  corner3 = Direction.UP;    }
            case WEST  -> { corner0 = Direction.UP;    corner1 = Direction.DOWN;  corner2 = Direction.NORTH; corner3 = Direction.SOUTH; }
            case EAST  -> { corner0 = Direction.DOWN;  corner1 = Direction.UP;    corner2 = Direction.NORTH; corner3 = Direction.SOUTH; }
            default -> throw new IllegalStateException("Unexpected face: " + face);
        }

        int aoIdx = AO_CORNER_FOR_VERTEX[face.ordinal()][vertexIndex];
        Direction sideA = (aoIdx == 0 || aoIdx == 1) ? corner0 : corner1;
        Direction sideB = (aoIdx == 0 || aoIdx == 3) ? corner3 : corner2;

        int fsx = face.getStepX();
        int fsy = face.getStepY();
        int fsz = face.getStepZ();
        int faceX = worldX + fsx;
        int faceY = worldY + fsy;
        int faceZ = worldZ + fsz;

        int ax = faceX + sideA.getStepX(), ay = faceY + sideA.getStepY(), az = faceZ + sideA.getStepZ();
        int bx = faceX + sideB.getStepX(), by = faceY + sideB.getStepY(), bz = faceZ + sideB.getStepZ();

        BlockPos.MutableBlockPos samplePos = scratch.mutablePos;
        BlockState stateA = sampleState(world, scratch, samplePos, ax, ay, az);
        int lightA = sampleLight(world, scratch, samplePos, stateA, ax, ay, az);
        float shadeA = stateA.getShadeBrightness(world, samplePos);

        BlockState stateB = sampleState(world, scratch, samplePos, bx, by, bz);
        int lightB = sampleLight(world, scratch, samplePos, stateB, bx, by, bz);
        float shadeB = stateB.getShadeBrightness(world, samplePos);

        boolean openA = isOpenAt(world, scratch, samplePos, ax + fsx, ay + fsy, az + fsz);
        boolean openB = isOpenAt(world, scratch, samplePos, bx + fsx, by + fsy, bz + fsz);

        float shadeD;
        int lightD;
        if (!openA && !openB) {
            if (sideA == corner0) {
                shadeD = shadeA;
                lightD = lightA;
            } else {
                int c0x = faceX + corner0.getStepX(), c0y = faceY + corner0.getStepY(), c0z = faceZ + corner0.getStepZ();
                BlockState state0 = sampleState(world, scratch, samplePos, c0x, c0y, c0z);
                lightD = sampleLight(world, scratch, samplePos, state0, c0x, c0y, c0z);
                shadeD = state0.getShadeBrightness(world, samplePos);
            }
        } else {
            int dx = ax + sideB.getStepX(), dy = ay + sideB.getStepY(), dz = az + sideB.getStepZ();
            BlockState diagState = sampleState(world, scratch, samplePos, dx, dy, dz);
            shadeD = diagState.getShadeBrightness(world, samplePos);
            lightD = sampleLight(world, scratch, samplePos, diagState, dx, dy, dz);
        }

        BlockState faceState = sampleState(world, scratch, samplePos, faceX, faceY, faceZ);
        int lightF = sampleLight(world, scratch, samplePos, faceState, faceX, faceY, faceZ);
        float shadeF = faceState.getShadeBrightness(world, samplePos);

        float ao = (shadeB + shadeA + shadeD + shadeF) * 0.25F;
        int blended = blend(lightB, lightA, lightD, lightF);
        //? if UNOBFUSCATED {
        /*float dirShade = scratch.applyDirectionalShade ? world.cardinalLighting().byFace(face) : 1.0f;
        *///?} else {
        float dirShade = world.getShade(face, scratch.applyDirectionalShade);
        //?}
        outBrightness[vertexIndex] = ao * dirShade;
        outLightmap[vertexIndex] = blended;
    }

    /**
     * Populates {@code outBrightness[0..3]}, {@code outLightmap[0..3]}, and {@code outTintR/G/B[0..3]}
     * for a sub-quad of size {@code subW x subH} with corner block positions {@code cb[0..3]}.
     * Deduplicates lighting and tint lookups when {@code subW == 1} or {@code subH == 1} (4x faster on
     * 1x1 quads, 2x faster on 1xN strips) and uses single-corner AO sampling when {@code subW > 1 && subH > 1}.
     */
    public static void computeSubQuadLightingAndTint(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int subW,
            int subH,
            int[][] cb,
            boolean applyTint,
            int tintIndex,
            BlockColors blockColors,
            BlockPos.MutableBlockPos tintPos,
            Scratch lighting,
            float[] outBrightness,
            int[] outLightmap,
            float[] outTintR,
            float[] outTintG,
            float[] outTintB
    ) {
        if (subW == 1 && subH == 1) {
            int wx = cb[0][0], wy = cb[0][1], wz = cb[0][2];
            computeTileLighting(world, state, face, wx, wy, wz, lighting);
            for (int i = 0; i < 4; i++) {
                outBrightness[i] = lighting.brightness[i];
                outLightmap[i] = lighting.lightmap[i];
            }
            int tint = applyTint ? tintColorForTile(state, world, wx, wy, wz, tintPos, blockColors, tintIndex) : 0xFFFFFF;
            float r = ((tint >> 16) & 0xFF) / 255.0f;
            float g = ((tint >> 8) & 0xFF) / 255.0f;
            float b = (tint & 0xFF) / 255.0f;
            for (int i = 0; i < 4; i++) {
                outTintR[i] = r;
                outTintG[i] = g;
                outTintB[i] = b;
            }
            return;
        }
        if (subH == 1) {
            // Corner 0 & 3 share cb[0]; corner 1 & 2 share cb[1].
            computeTileLighting(world, state, face, cb[0][0], cb[0][1], cb[0][2], lighting);
            outBrightness[0] = lighting.brightness[0]; outLightmap[0] = lighting.lightmap[0];
            outBrightness[3] = lighting.brightness[3]; outLightmap[3] = lighting.lightmap[3];
            int t0 = applyTint ? tintColorForTile(state, world, cb[0][0], cb[0][1], cb[0][2], tintPos, blockColors, tintIndex) : 0xFFFFFF;
            float r0 = ((t0 >> 16) & 0xFF) / 255.0f, g0 = ((t0 >> 8) & 0xFF) / 255.0f, b0 = (t0 & 0xFF) / 255.0f;
            outTintR[0] = r0; outTintG[0] = g0; outTintB[0] = b0;
            outTintR[3] = r0; outTintG[3] = g0; outTintB[3] = b0;

            computeTileLighting(world, state, face, cb[1][0], cb[1][1], cb[1][2], lighting);
            outBrightness[1] = lighting.brightness[1]; outLightmap[1] = lighting.lightmap[1];
            outBrightness[2] = lighting.brightness[2]; outLightmap[2] = lighting.lightmap[2];
            int t1 = applyTint ? tintColorForTile(state, world, cb[1][0], cb[1][1], cb[1][2], tintPos, blockColors, tintIndex) : 0xFFFFFF;
            float r1 = ((t1 >> 16) & 0xFF) / 255.0f, g1 = ((t1 >> 8) & 0xFF) / 255.0f, b1 = (t1 & 0xFF) / 255.0f;
            outTintR[1] = r1; outTintG[1] = g1; outTintB[1] = b1;
            outTintR[2] = r1; outTintG[2] = g1; outTintB[2] = b1;
            return;
        }
        if (subW == 1) {
            // Corner 0 & 1 share cb[0]; corner 2 & 3 share cb[2].
            computeTileLighting(world, state, face, cb[0][0], cb[0][1], cb[0][2], lighting);
            outBrightness[0] = lighting.brightness[0]; outLightmap[0] = lighting.lightmap[0];
            outBrightness[1] = lighting.brightness[1]; outLightmap[1] = lighting.lightmap[1];
            int t0 = applyTint ? tintColorForTile(state, world, cb[0][0], cb[0][1], cb[0][2], tintPos, blockColors, tintIndex) : 0xFFFFFF;
            float r0 = ((t0 >> 16) & 0xFF) / 255.0f, g0 = ((t0 >> 8) & 0xFF) / 255.0f, b0 = (t0 & 0xFF) / 255.0f;
            outTintR[0] = r0; outTintG[0] = g0; outTintB[0] = b0;
            outTintR[1] = r0; outTintG[1] = g0; outTintB[1] = b0;

            computeTileLighting(world, state, face, cb[2][0], cb[2][1], cb[2][2], lighting);
            outBrightness[2] = lighting.brightness[2]; outLightmap[2] = lighting.lightmap[2];
            outBrightness[3] = lighting.brightness[3]; outLightmap[3] = lighting.lightmap[3];
            int t2 = applyTint ? tintColorForTile(state, world, cb[2][0], cb[2][1], cb[2][2], tintPos, blockColors, tintIndex) : 0xFFFFFF;
            float r2 = ((t2 >> 16) & 0xFF) / 255.0f, g2 = ((t2 >> 8) & 0xFF) / 255.0f, b2 = (t2 & 0xFF) / 255.0f;
            outTintR[2] = r2; outTintG[2] = g2; outTintB[2] = b2;
            outTintR[3] = r2; outTintG[3] = g2; outTintB[3] = b2;
            return;
        }
        for (int i = 0; i < 4; i++) {
            int wx = cb[i][0], wy = cb[i][1], wz = cb[i][2];
            computeSingleCornerLighting(world, state, face, wx, wy, wz, i, lighting, outBrightness, outLightmap);
            int tint = applyTint ? tintColorForTile(state, world, wx, wy, wz, tintPos, blockColors, tintIndex) : 0xFFFFFF;
            outTintR[i] = ((tint >> 16) & 0xFF) / 255.0f;
            outTintG[i] = ((tint >> 8) & 0xFF) / 255.0f;
            outTintB[i] = (tint & 0xFF) / 255.0f;
        }
    }

    /**
     * Returns true iff every LIGHT_STEP-strided sample tile across a merged {@code W x H} quad
     * produces identical smooth/flat lighting and biome tint. When true, the caller can emit a single
     * {@code W x H} quad instead of up to 16 subdivided {@code 4x4} sub-quads with zero visual loss.
     */
    public static boolean isUniformQuad(
            BlockAndTintGetter world,
            GreedyMesher.GreedyQuad quad,
            int baseX,
            int baseY,
            int baseZ,
            int lightStep,
            boolean applyTint,
            int tintIndex,
            BlockColors blockColors,
            BlockPos.MutableBlockPos tintPos,
            Scratch lighting
    ) {
        int W = quad.width();
        int H = quad.height();
        if (W <= lightStep && H <= lightStep) {
            return true;
        }
        Direction face = quad.face();
        BlockState state = quad.state();
        int qx = baseX + quad.x();
        int qy = baseY + quad.y();
        int qz = baseZ + quad.z();

        // Fast pre-check (aggressive mode only): in non-aggressive mode computeAoKey already
        // guarantees every cell in the quad has identical face light, whereas aggressive quads
        // frequently span light gradients and can short-circuit here before 9-neighbor AO work.
        if (GreedyConfig.aggressiveGreedy()) {
            int fsx = face.getStepX();
            int fsy = face.getStepY();
            int fsz = face.getStepZ();
            int refFaceLight = sampleFaceLight(world, lighting, qx + fsx, qy + fsy, qz + fsz);
            if (!latticeFaceLightMatches(world, lighting, face, qx, qy, qz, fsx, fsy, fsz, W, H, lightStep, refFaceLight)) {
                return false;
            }
        }

        // Sample origin tile (0, 0) as reference: all 4 corners must already be uniform on it.
        computeTileLighting(world, state, face, qx, qy, qz, lighting);
        float refBr = lighting.brightness[0];
        int refLm = lighting.lightmap[0];
        for (int i = 1; i < 4; i++) {
            if (lighting.lightmap[i] != refLm || Math.abs(lighting.brightness[i] - refBr) > 1.0e-4f) {
                return false;
            }
        }
        int refTint = applyTint ? tintColorForTile(state, world, qx, qy, qz, tintPos, blockColors, tintIndex) : 0xFFFFFF;

        // Probe the LIGHT_STEP lattice (including the far edges W-1 and H-1) so localized light
        // sources (e.g., a torch in the middle of a 16x16 floor) or biome borders are never missed.
        for (int sv = 0; sv < H; sv += lightStep) {
            int tv = Math.min(sv, H - 1);
            if (!checkUniformRow(world, state, face, qx, qy, qz, W, tv, lightStep,
                    applyTint, tintIndex, blockColors, tintPos, lighting, refBr, refLm, refTint)) {
                return false;
            }
        }
        if ((H - 1) % lightStep != 0) {
            if (!checkUniformRow(world, state, face, qx, qy, qz, W, H - 1, lightStep,
                    applyTint, tintIndex, blockColors, tintPos, lighting, refBr, refLm, refTint)) {
                return false;
            }
        }
        return true;
    }

    private static int sampleFaceLight(BlockAndTintGetter world, Scratch scratch, int x, int y, int z) {
        GreedySectionCache cache = scratch.cache;
        if (cache != null) {
            return cache.light(x, y, z);
        }
        scratch.mutablePos.set(x, y, z);
        return greedyMeshing$getLightColor(world, world.getBlockState(scratch.mutablePos), scratch.mutablePos);
    }

    private static boolean latticeFaceLightMatches(
            BlockAndTintGetter world, Scratch scratch, Direction face,
            int qx, int qy, int qz, int fsx, int fsy, int fsz,
            int W, int H, int lightStep, int refLight
    ) {
        // Check far corners first for the fastest possible mismatch exit.
        if (!faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, W - 1, 0, refLight)
                || !faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, 0, H - 1, refLight)
                || !faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, W - 1, H - 1, refLight)) {
            return false;
        }
        for (int sv = 0; sv < H; sv += lightStep) {
            int tv = Math.min(sv, H - 1);
            for (int su = 0; su < W; su += lightStep) {
                int tu = Math.min(su, W - 1);
                if (tu == 0 && tv == 0) continue;
                if (!faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, tu, tv, refLight)) {
                    return false;
                }
            }
            if ((W - 1) % lightStep != 0
                    && !faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, W - 1, tv, refLight)) {
                return false;
            }
        }
        if ((H - 1) % lightStep != 0) {
            for (int su = 0; su < W; su += lightStep) {
                int tu = Math.min(su, W - 1);
                if (!faceLightAt(world, scratch, face, qx, qy, qz, fsx, fsy, fsz, tu, H - 1, refLight)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean faceLightAt(
            BlockAndTintGetter world, Scratch scratch, Direction face,
            int qx, int qy, int qz, int fsx, int fsy, int fsz,
            int tu, int tv, int refLight
    ) {
        int wx, wy, wz;
        switch (face) {
            case NORTH, SOUTH -> { wx = qx + tu; wy = qy + tv; wz = qz; }
            case WEST, EAST   -> { wx = qx;      wy = qy + tv; wz = qz + tu; }
            default           -> { wx = qx + tu; wy = qy;      wz = qz + tv; }
        }
        return sampleFaceLight(world, scratch, wx + fsx, wy + fsy, wz + fsz) == refLight;
    }

    private static boolean checkUniformRow(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int qx, int qy, int qz,
            int W, int tv, int lightStep,
            boolean applyTint, int tintIndex, BlockColors blockColors,
            BlockPos.MutableBlockPos tintPos, Scratch lighting,
            float refBr, int refLm, int refTint
    ) {
        for (int su = 0; su < W; su += lightStep) {
            int tu = Math.min(su, W - 1);
            if (tu == 0 && tv == 0) continue;
            if (!tileMatchesUniform(world, state, face, qx, qy, qz, tu, tv,
                    applyTint, tintIndex, blockColors, tintPos, lighting, refBr, refLm, refTint)) {
                return false;
            }
        }
        if ((W - 1) % lightStep != 0) {
            return tileMatchesUniform(world, state, face, qx, qy, qz, W - 1, tv,
                    applyTint, tintIndex, blockColors, tintPos, lighting, refBr, refLm, refTint);
        }
        return true;
    }

    private static boolean tileMatchesUniform(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int qx, int qy, int qz,
            int tu, int tv,
            boolean applyTint, int tintIndex, BlockColors blockColors,
            BlockPos.MutableBlockPos tintPos, Scratch lighting,
            float refBr, int refLm, int refTint
    ) {
        int wx, wy, wz;
        switch (face) {
            case NORTH, SOUTH -> { wx = qx + tu; wy = qy + tv; wz = qz; }
            case WEST, EAST   -> { wx = qx;      wy = qy + tv; wz = qz + tu; }
            default           -> { wx = qx + tu; wy = qy;      wz = qz + tv; }
        }
        if (applyTint) {
            int tint = tintColorForTile(state, world, wx, wy, wz, tintPos, blockColors, tintIndex);
            if (tint != refTint) {
                return false;
            }
        }
        computeTileLighting(world, state, face, wx, wy, wz, lighting);
        for (int i = 0; i < 4; i++) {
            if (lighting.lightmap[i] != refLm || Math.abs(lighting.brightness[i] - refBr) > 1.0e-4f) {
                return false;
            }
        }
        return true;
    }

    public static int tintColorForTile(
            BlockState state,
            BlockAndTintGetter world,
            int worldX,
            int worldY,
            int worldZ,
            BlockPos.MutableBlockPos samplePos,
            BlockColors blockColors,
            int tintIndex
    ) {
        samplePos.set(worldX, worldY, worldZ);
        if (state.is(Blocks.WATER)) {
            //? if UNOBFUSCATED {
            /*return 0xFFFFFF;
            *///?} else {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(Fluids.WATER);
            return handler != null ? handler.getFluidColor(world, samplePos, state.getFluidState()) : 0xFFFFFF;
            //?}
        }
        //? if UNOBFUSCATED {
        /*var tintSource = blockColors.getTintSource(state, tintIndex);
        int tint = tintSource == null ? -1 : tintSource.colorInWorld(state, world, samplePos);
        *///?} else {
        int tint = blockColors.getColor(state, world, samplePos, tintIndex);
        //?}
        return tint == -1 ? 0xFFFFFF : tint;
    }

    /**
     * Height of a water quad's top edge (1.0 for non-water or submerged water, ownHeight for exposed
     * surface water). Uses {@code cache} when available to avoid uncached world lookups.
     */
    public static float waterSurfaceTop(
            BlockAndTintGetter world,
            GreedySectionCache cache,
            BlockState state,
            int worldX,
            int worldY,
            int worldZ,
            BlockPos.MutableBlockPos scratch
    ) {
        if (!state.is(Blocks.WATER)) {
            return 1.0f;
        }
        BlockState above;
        if (cache != null) {
            above = cache.state(worldX, worldY + 1, worldZ);
        } else {
            scratch.set(worldX, worldY + 1, worldZ);
            above = world.getBlockState(scratch);
        }
        if (above.getFluidState().getType() == Fluids.WATER) {
            return 1.0f;
        }
        return state.getFluidState().getOwnHeight();
    }

    /**
     * Flat lighting for greedy merged quads — samples the light level at a specific
     * block position without AO. Used per-corner on merged faces so the GPU
     * interpolates a smooth light gradient without broken AO artifacts.
     */
    public static void computeGreedyCornerLighting(
            BlockAndTintGetter world,
            Direction face,
            int worldX,
            int worldY,
            int worldZ,
            Scratch scratch,
            int cornerIndex
    ) {
        BlockPos.MutableBlockPos samplePos = scratch.mutablePos;
        samplePos.set(worldX + face.getStepX(), worldY + face.getStepY(), worldZ + face.getStepZ());
        BlockState cornerState = world.getBlockState(samplePos);
        int packedLight = greedyMeshing$getLightColor(world, cornerState, samplePos);
        //? if UNOBFUSCATED {
        /*float shade = scratch.applyDirectionalShade ? world.cardinalLighting().byFace(face) : 1.0f;
        *///?} else {
        float shade = world.getShade(face, scratch.applyDirectionalShade);
        //?}
        scratch.brightness[cornerIndex] = shade;
        scratch.lightmap[cornerIndex] = packedLight;
    }

    private static boolean useSmoothLighting(BlockState state) {
        //? if UNOBFUSCATED {
        /*return Minecraft.getInstance().options.ambientOcclusion().get() && state.getLightEmission() == 0;
        *///?} else {
        return Minecraft.useAmbientOcclusion() && state.getLightEmission() == 0;
        //?}
    }

    private static void fillFlatLighting(
            BlockAndTintGetter world,
            BlockState state,
            Direction face,
            int worldX,
            int worldY,
            int worldZ,
            Scratch scratch
    ) {
        BlockPos.MutableBlockPos samplePos = scratch.mutablePos;
        int sx, sy, sz;
        // Emissive blocks must retain their own block light when a translucent block is
        // adjacent to the face. Sampling the adjacent block is correct for ordinary opaque
        // blocks, but tinted glass intentionally blocks light, so using its lightmap position
        // makes sea lanterns (and other light-emitting blocks) render dark through the glass.
        if (state.getLightEmission() > 0) {
            sx = worldX; sy = worldY; sz = worldZ;
        } else {
            sx = worldX + face.getStepX(); sy = worldY + face.getStepY(); sz = worldZ + face.getStepZ();
        }
        BlockState faceState = sampleState(world, scratch, samplePos, sx, sy, sz);
        int packedLight = sampleLight(world, scratch, samplePos, faceState, sx, sy, sz);
        //? if UNOBFUSCATED {
        /*float shade = scratch.applyDirectionalShade ? world.cardinalLighting().byFace(face) : 1.0f;
        *///?} else {
        float shade = world.getShade(face, scratch.applyDirectionalShade);
        //?}
        Arrays.fill(scratch.brightness, shade);
        Arrays.fill(scratch.lightmap, packedLight);
    }

    private static boolean isOpen(BlockAndTintGetter world, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        pos.set(x, y, z);
        BlockState state = world.getBlockState(pos);
        //? if >=26.3 {
        /*return state.isLightPermeable();
        *///?} else if UNOBFUSCATED {
        /*return !state.isViewBlocking(world, pos) || state.getLightDampening() == 0;
        *///?} else if >=1.21.2 {
        return !state.isViewBlocking(world, pos) || state.getLightBlock() == 0;
        //?} else {
        /*return !state.isViewBlocking(world, pos) || state.getLightBlock(world, pos) == 0;
        *///?}
    }

    private static int greedyMeshing$getLightColor(BlockAndTintGetter world, BlockState state, BlockPos pos) {
        //? if >=26.2 {
        /*return LIGHTER.get().getLightCoords(state, world, pos);
        *///?} else if UNOBFUSCATED {
        /*return LevelRenderer.getLightCoords(world, pos);
        *///?} else {
        return LevelRenderer.getLightColor(world, pos);
        //?}
    }

    /** Positions the shared scratch pos at (x, y, z) and returns the state there, via the section cache when set. */
    private static BlockState sampleState(BlockAndTintGetter world, Scratch scratch, BlockPos.MutableBlockPos pos,
                                          int x, int y, int z) {
        pos.set(x, y, z);
        GreedySectionCache cache = scratch.cache;
        return cache != null ? cache.state(x, y, z) : world.getBlockState(pos);
    }

    private static int sampleLight(BlockAndTintGetter world, Scratch scratch, BlockPos.MutableBlockPos pos,
                                   BlockState state, int x, int y, int z) {
        GreedySectionCache cache = scratch.cache;
        return cache != null ? cache.light(x, y, z) : greedyMeshing$getLightColor(world, state, pos);
    }

    private static boolean isOpenAt(BlockAndTintGetter world, Scratch scratch, BlockPos.MutableBlockPos pos,
                                    int x, int y, int z) {
        GreedySectionCache cache = scratch.cache;
        return cache != null ? !cache.occludes(x, y, z) : isOpen(world, pos, x, y, z);
    }

    /** Packed light for an already-resolved state at {@code pos}. */
    public static int lightAt(BlockAndTintGetter world, BlockState state, BlockPos pos) {
        return greedyMeshing$getLightColor(world, state, pos);
    }

    /** Packed block/sky light at a face sample, using the version-correct light API. */
    public static int mergeLightKey(BlockAndTintGetter world, BlockPos pos) {
        return greedyMeshing$getLightColor(world, world.getBlockState(pos), pos);
    }

    private static int blend(int a, int b, int c, int d) {
        if (a == 0) {
            a = d;
        }
        if (b == 0) {
            b = d;
        }
        if (c == 0) {
            c = d;
        }
        return ((a + b + c + d) >> 2) & 0xFF00FF;
    }

    public static final class Scratch {
        public final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
        public final float[] brightness = new float[4];
        public final int[] lightmap = new int[4];
        // Set once per section build. False inside a Sable sub-level, whose own shader applies
        // directional shading dynamically — baking ours in on top would double it (issue #4).
        public boolean applyDirectionalShade = true;
        // Optional per-section neighbour cache (Sodium path). Null means read straight from the world.
        public GreedySectionCache cache;
    }
}
