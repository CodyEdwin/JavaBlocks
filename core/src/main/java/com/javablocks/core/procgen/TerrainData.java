package com.javablocks.core.procgen;

import com.javablocks.core.render.MeshData;

/**
 * Heightfield terrain with normalized elevations (0..1), moisture and derived biomes. Provides
 * bilinear sampling for gameplay placement and conversion to a triangulated {@link MeshData}.
 */
public final class TerrainData {
    public enum Biome { WATER, BEACH, DESERT, GRASSLAND, FOREST, ROCK, SNOW }

    final int width;
    final int height;
    final float worldSize;
    final float heightScale;
    final float waterLevel;
    final float[] heights;
    final float[] moisture;
    final Biome[] biomes;

    TerrainData(int width, int height, float worldSize, float heightScale, float waterLevel,
                float[] heights, float[] moisture) {
        this.width = width;
        this.height = height;
        this.worldSize = worldSize;
        this.heightScale = heightScale;
        this.waterLevel = waterLevel;
        this.heights = heights;
        this.moisture = moisture;
        this.biomes = new Biome[width * height];
        reclassifyBiomes();
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public float worldSize() {
        return worldSize;
    }

    public float heightScale() {
        return heightScale;
    }

    public float waterLevel() {
        return waterLevel;
    }

    public float cellWorldSize() {
        return worldSize / Math.max(1, Math.max(width - 1, height - 1));
    }

    /** Defensive copy of the normalized heightfield in row-major (z * width + x) order. */
    public float[] copyHeights() {
        return heights.clone();
    }

    public float normalizedHeight(int x, int z) {
        checkCell(x, z);
        return heights[z * width + x];
    }

    public float moistureAt(int x, int z) {
        checkCell(x, z);
        return moisture[z * width + x];
    }

    public Biome biomeAt(int x, int z) {
        checkCell(x, z);
        return biomes[z * width + x];
    }

    public float heightMetersAt(int x, int z) {
        return normalizedHeight(x, z) * heightScale;
    }

    public float worldX(int x) {
        return ((float) x / (width - 1) - 0.5f) * worldSize;
    }

    public float worldZ(int z) {
        return ((float) z / (height - 1) - 0.5f) * worldSize;
    }

    public float cellX(float u) {
        return Math.max(0f, Math.min(width - 1, u * (width - 1)));
    }

    public float cellZ(float v) {
        return Math.max(0f, Math.min(height - 1, v * (height - 1)));
    }

    /** Bilinear elevation in normalized units for normalized coordinates (0..1). */
    public float sampleNormalized(float u, float v) {
        float cx = cellX(u);
        float cz = cellZ(v);
        int x0 = Math.min(width - 2, (int) cx);
        int z0 = Math.min(height - 2, (int) cz);
        float tx = cx - x0;
        float tz = cz - z0;
        float h00 = heights[z0 * width + x0];
        float h10 = heights[z0 * width + x0 + 1];
        float h01 = heights[(z0 + 1) * width + x0];
        float h11 = heights[(z0 + 1) * width + x0 + 1];
        return lerp(lerp(h00, h10, tx), lerp(h01, h11, tx), tz);
    }

    public float sampleMoisture(float u, float v) {
        float cx = cellX(u);
        float cz = cellZ(v);
        int x0 = Math.min(width - 2, (int) cx);
        int z0 = Math.min(height - 2, (int) cz);
        float tx = cx - x0;
        float tz = cz - z0;
        float m00 = moisture[z0 * width + x0];
        float m10 = moisture[z0 * width + x0 + 1];
        float m01 = moisture[(z0 + 1) * width + x0];
        float m11 = moisture[(z0 + 1) * width + x0 + 1];
        return lerp(lerp(m00, m10, tx), lerp(m01, m11, tx), tz);
    }

    public float sampleHeightMeters(float u, float v) {
        return sampleNormalized(u, v) * heightScale;
    }

    public Biome biomeAtWorld(float x, float z) {
        float u = Math.max(0f, Math.min(1f, x / worldSize + 0.5f));
        float v = Math.max(0f, Math.min(1f, z / worldSize + 0.5f));
        return biomes[Math.round(cellZ(v)) * width + Math.round(cellX(u))];
    }

    /** Magnitude of the terrain slope in meters per world meter at a normalized sample point. */
    public float sampleSlope(float u, float v) {
        float step = 1f / Math.max(1, Math.max(width - 1, height - 1));
        float hL = sampleNormalized(Math.max(0f, u - step), v);
        float hR = sampleNormalized(Math.min(1f, u + step), v);
        float hD = sampleNormalized(u, Math.max(0f, v - step));
        float hU = sampleNormalized(u, Math.min(1f, v + step));
        float worldStep = step * worldSize;
        float dx = (hR - hL) * heightScale / (2f * worldStep);
        float dz = (hU - hD) * heightScale / (2f * worldStep);
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    public void reclassifyBiomes() {
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int idx = z * width + x;
                biomes[idx] = classify(heights[idx], moisture[idx], waterLevel);
            }
        }
    }

    public static Biome classify(float h, float m, float waterLevel) {
        if (h < waterLevel) return Biome.WATER;
        if (h < waterLevel + 0.055f) return Biome.BEACH;
        if (h > 0.80f) return Biome.SNOW;
        if (h > 0.66f) return Biome.ROCK;
        if (m < 0.32f) return Biome.DESERT;
        if (m < 0.55f) return Biome.GRASSLAND;
        return Biome.FOREST;
    }

    /** Builds a smooth-normal triangulated grid mesh spanning local XZ [-0.5, 0.5]. */
    public MeshData toMeshData() {
        int quads = (width - 1) * (height - 1);
        float[] vertices = new float[quads * 6 * MeshData.FLOATS_PER_VERTEX];
        int out = 0;
        for (int z = 0; z < height - 1; z++) {
            for (int x = 0; x < width - 1; x++) {
                out = writeVertex(vertices, out, x, z);
                out = writeVertex(vertices, out, x, z + 1);
                out = writeVertex(vertices, out, x + 1, z + 1);
                out = writeVertex(vertices, out, x, z);
                out = writeVertex(vertices, out, x + 1, z + 1);
                out = writeVertex(vertices, out, x + 1, z);
            }
        }
        return MeshData.of(vertices);
    }

    private int writeVertex(float[] out, int offset, int x, int z) {
        float lx = (float) x / (width - 1) - 0.5f;
        float lz = (float) z / (height - 1) - 0.5f;
        float ly = heights[z * width + x] * heightScale;
        int xm = Math.max(0, x - 1), xp = Math.min(width - 1, x + 1);
        int zm = Math.max(0, z - 1), zp = Math.min(height - 1, z + 1);
        float dx = (heights[z * width + xp] - heights[z * width + xm]) * heightScale / Math.max(1.0e-6f, (xp - xm) * 1f / (width - 1));
        float dz = (heights[zp * width + x] - heights[zm * width + x]) * heightScale / Math.max(1.0e-6f, (zp - zm) * 1f / (height - 1));
        float nx = -dx;
        float ny = 1f;
        float nz = -dz;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        out[offset++] = lx;
        out[offset++] = ly;
        out[offset++] = lz;
        out[offset++] = nx / len;
        out[offset++] = ny / len;
        out[offset++] = nz / len;
        out[offset++] = (float) x / (width - 1);
        out[offset++] = (float) z / (height - 1);
        return offset;
    }

    private void checkCell(int x, int z) {
        if (x < 0 || z < 0 || x >= width || z >= height) {
            throw new IndexOutOfBoundsException("cell out of range: " + x + "," + z);
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
