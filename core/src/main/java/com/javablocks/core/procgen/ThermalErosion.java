package com.javablocks.core.procgen;

import java.util.Arrays;

/**
 * Thermal erosion: material above the talus angle moves to lower neighbors until slopes relax.
 * Operates on normalized grid elevations and reclassifies biomes afterwards.
 */
public final class ThermalErosion {
    private ThermalErosion() {
    }

    public static void erode(TerrainData terrain, int iterations, float talus, float rate) {
        if (iterations < 0) throw new IllegalArgumentException("iterations must be >= 0");
        if (talus < 0f) throw new IllegalArgumentException("talus must be >= 0");
        if (rate < 0f || rate > 1f) throw new IllegalArgumentException("rate must be in [0,1]");
        int w = terrain.width;
        int h = terrain.height;
        float[] heights = terrain.heights;
        float[] delta = new float[w * h];
        for (int iteration = 0; iteration < iterations; iteration++) {
            Arrays.fill(delta, 0f);
            for (int z = 1; z < h - 1; z++) {
                for (int x = 1; x < w - 1; x++) {
                    int idx = z * w + x;
                    float current = heights[idx];
                    relax(x, z, idx, x + 1, z, current, terrain, delta, talus, rate);
                    relax(x, z, idx, x - 1, z, current, terrain, delta, talus, rate);
                    relax(x, z, idx, x, z + 1, current, terrain, delta, talus, rate);
                    relax(x, z, idx, x, z - 1, current, terrain, delta, talus, rate);
                }
            }
            for (int i = 0; i < heights.length; i++) {
                if (delta[i] != 0f) heights[i] = Math.max(0f, heights[i] + delta[i]);
            }
        }
        if (iterations > 0) terrain.reclassifyBiomes();
    }

    private static void relax(int x, int z, int idx, int nx, int nz, float current, TerrainData terrain,
                              float[] delta, float talus, float rate) {
        int neighborIdx = nz * terrain.width + nx;
        float difference = current - terrain.heights[neighborIdx];
        if (difference > talus) {
            float moved = (difference - talus) * rate * 0.25f;
            delta[idx] -= moved;
            delta[neighborIdx] += moved;
        }
    }
}
