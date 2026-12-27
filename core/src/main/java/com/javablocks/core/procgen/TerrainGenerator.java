package com.javablocks.core.procgen;

/** Fractal-noise terrain generator with seeded biomes, parameterized height scale and water level. */
public final class TerrainGenerator {
    /** Generator settings; defaults produce a varied 129x129 island-like landscape. */
    public static final class Params {
        public int width = 129;
        public int height = 129;
        public long seed = 1337L;
        public float worldSize = 100f;
        public float heightScale = 22f;
        public int octaves = 5;
        public float persistence = 0.5f;
        public float lacunarity = 2.0f;
        public float baseFrequency = 3.0f;
        public float moistureFrequency = 2.1f;
        public float waterLevel = 0.32f;

        public Params() {
        }

        public Params(int width, int height, long seed) {
            this.width = width;
            this.height = height;
            this.seed = seed;
        }

        public Params validate() {
            if (width < 2 || height < 2) throw new IllegalArgumentException("terrain dimensions must be >= 2");
            if (width > 2048 || height > 2048) throw new IllegalArgumentException("terrain dimensions too large");
            if (!(worldSize > 0f) || !Float.isFinite(worldSize)) throw new IllegalArgumentException("worldSize must be > 0");
            if (!(heightScale > 0f) || !Float.isFinite(heightScale)) throw new IllegalArgumentException("heightScale must be > 0");
            if (octaves < 1 || octaves > 12) throw new IllegalArgumentException("octaves must be in 1..12");
            if (!(persistence > 0f) || !(lacunarity > 0f)) throw new IllegalArgumentException("noise persistence/lacunarity must be > 0");
            if (!(baseFrequency > 0f) || !(moistureFrequency > 0f)) throw new IllegalArgumentException("frequencies must be > 0");
            if (waterLevel < 0f || waterLevel > 1f) throw new IllegalArgumentException("waterLevel must be in [0,1]");
            return this;
        }
    }

    public TerrainData generate(Params params) {
        params.validate();
        PerlinNoise elevationNoise = new PerlinNoise(params.seed);
        PerlinNoise moistureNoise = new PerlinNoise(params.seed ^ 0x9E3779B97F4A7C15L);
        float[] heights = new float[params.width * params.height];
        float[] moisture = new float[params.width * params.height];
        for (int z = 0; z < params.height; z++) {
            float v = (float) z / (params.height - 1);
            for (int x = 0; x < params.width; x++) {
                float u = (float) x / (params.width - 1);
                float elevation = elevationNoise.fbm2D(u * params.baseFrequency, v * params.baseFrequency,
                        params.octaves, params.lacunarity, params.persistence);
                float h = 0.5f + 0.78f * elevation;
                // Gentle edge falloff makes the terrain read as a coherent island/playfield.
                float edge = Math.min(Math.min(u, 1f - u), Math.min(v, 1f - v));
                float falloff = 0.5f + 0.5f * Math.min(1f, edge / 0.10f);
                h = clamp01(0.5f + (h - 0.5f) * falloff + (falloff - 1f) * 0.10f);
                float wet = moistureNoise.fbm2D(u * params.moistureFrequency + 17.3f, v * params.moistureFrequency - 8.7f,
                        4, 2.0f, 0.5f);
                int idx = z * params.width + x;
                heights[idx] = h;
                moisture[idx] = clamp01(0.5f + 0.62f * wet);
            }
        }
        return new TerrainData(params.width, params.height, params.worldSize, params.heightScale, params.waterLevel, heights, moisture);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
