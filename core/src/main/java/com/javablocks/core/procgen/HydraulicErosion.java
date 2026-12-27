package com.javablocks.core.procgen;

import java.util.Random;

/**
 * Particle-based hydraulic erosion. Droplets follow the terrain gradient, pick up sediment when
 * carrying under-capacity water and deposit it when moving uphill or over capacity.
 */
public final class HydraulicErosion {
    private HydraulicErosion() {
    }

    public static void erode(TerrainData terrain, int droplets, int maxSteps, long seed,
                             float erosionRate, float depositionRate, float inertia, float capacityFactor) {
        if (droplets < 0 || maxSteps < 1) throw new IllegalArgumentException("invalid droplet/step counts");
        if (erosionRate < 0f || depositionRate < 0f || depositionRate > 1f) throw new IllegalArgumentException("invalid erosion/deposition rate");
        if (inertia < 0f || inertia > 1f) throw new IllegalArgumentException("inertia must be in [0,1]");
        if (!(capacityFactor > 0f)) throw new IllegalArgumentException("capacityFactor must be > 0");
        int w = terrain.width;
        int h = terrain.height;
        float[] heights = terrain.heights;
        Random random = new Random(seed);
        float[] gradient = new float[2];
        for (int drop = 0; drop < droplets; drop++) {
            float x = 1f + random.nextFloat() * (w - 3f);
            float z = 1f + random.nextFloat() * (h - 3f);
            float dirX = 0f;
            float dirZ = 0f;
            float speed = 1f;
            float water = 1f;
            float sediment = 0f;
            for (int step = 0; step < maxSteps; step++) {
                int nodeX = (int) x;
                int nodeZ = (int) z;
                if (nodeX < 1 || nodeZ < 1 || nodeX >= w - 2 || nodeZ >= h - 2) break;
                float cellX = x - nodeX;
                float cellZ = z - nodeZ;
                float height = sampleHeightAndGradient(heights, w, h, x, z, gradient);
                dirX = dirX * inertia - gradient[0] * (1f - inertia);
                dirZ = dirZ * inertia - gradient[1] * (1f - inertia);
                float len = (float) Math.sqrt(dirX * dirX + dirZ * dirZ);
                if (len < 1.0e-6f) {
                    double angle = random.nextDouble() * Math.PI * 2.0;
                    dirX = (float) Math.cos(angle);
                    dirZ = (float) Math.sin(angle);
                } else {
                    dirX /= len;
                    dirZ /= len;
                }
                float nextX = x + dirX;
                float nextZ = z + dirZ;
                if (nextX < 1f || nextZ < 1f || nextX > w - 2f || nextZ > h - 2f) break;
                float nextHeight = sampleHeightAndGradient(heights, w, h, nextX, nextZ, gradient);
                float deltaHeight = nextHeight - height;
                float capacity = Math.max(-deltaHeight * speed * water * capacityFactor, 0.0005f);
                if (sediment > capacity || deltaHeight > 0f) {
                    float deposit = deltaHeight > 0f
                            ? Math.min(deltaHeight, sediment)
                            : (sediment - capacity) * depositionRate;
                    sediment -= deposit;
                    heights[nodeZ * w + nodeX] += deposit * (1f - cellX) * (1f - cellZ);
                    heights[nodeZ * w + nodeX + 1] += deposit * cellX * (1f - cellZ);
                    heights[(nodeZ + 1) * w + nodeX] += deposit * (1f - cellX) * cellZ;
                    heights[(nodeZ + 1) * w + nodeX + 1] += deposit * cellX * cellZ;
                } else {
                    float erode = Math.min((capacity - sediment) * erosionRate, -deltaHeight);
                    erode = Math.min(erode, Math.max(0f, heights[nodeZ * w + nodeX] - 0.001f) * 4f);
                    sediment += erode;
                    heights[nodeZ * w + nodeX] -= erode * (1f - cellX) * (1f - cellZ);
                    heights[nodeZ * w + nodeX + 1] -= erode * cellX * (1f - cellZ);
                    heights[(nodeZ + 1) * w + nodeX + 1] -= erode * cellX * cellZ;
                    heights[(nodeZ + 1) * w + nodeX] -= erode * (1f - cellX) * cellZ;
                }
                speed = (float) Math.sqrt(Math.max(0f, speed * speed + -deltaHeight * 4f));
                water *= 0.985f;
                x = nextX;
                z = nextZ;
            }
        }
        if (droplets > 0) terrain.reclassifyBiomes();
    }

    private static float sampleHeightAndGradient(float[] heights, int w, int h, float x, float z, float[] gradient) {
        int x0 = Math.min(w - 2, (int) x);
        int z0 = Math.min(h - 2, (int) z);
        float tx = x - x0;
        float tz = z - z0;
        float h00 = heights[z0 * w + x0];
        float h10 = heights[z0 * w + x0 + 1];
        float h01 = heights[(z0 + 1) * w + x0];
        float h11 = heights[(z0 + 1) * w + x0 + 1];
        gradient[0] = (h10 - h00) * (1f - tz) + (h11 - h01) * tz;
        gradient[1] = (h01 - h00) * (1f - tx) + (h11 - h10) * tx;
        return h00 * (1f - tx) * (1f - tz) + h10 * tx * (1f - tz) + h01 * (1f - tx) * tz + h11 * tx * tz;
    }
}
