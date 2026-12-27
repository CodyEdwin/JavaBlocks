package com.javablocks.core.procgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Deterministic jittered-grid scattering of foliage/props subject to height, moisture, slope and spacing rules. */
public final class PropScatter {
    public static final class ScatterConfig {
        public long seed = 42L;
        public int targetCount = 100;
        public float minHeight = 0.38f;
        public float maxHeight = 0.75f;
        public float minMoisture = 0f;
        public float maxMoisture = 1f;
        public float maxSlope = 2.5f;
        public float minScale = 0.75f;
        public float maxScale = 1.4f;
        public float minSpacing = 0f;
        public float jitter = 0.35f;
        public String[] prefabIds = {"tree"};

        public ScatterConfig validate() {
            if (targetCount < 0) throw new IllegalArgumentException("targetCount must be >= 0");
            if (minHeight > maxHeight) throw new IllegalArgumentException("minHeight > maxHeight");
            if (minMoisture > maxMoisture) throw new IllegalArgumentException("minMoisture > maxMoisture");
            if (maxSlope < 0f || minSpacing < 0f) throw new IllegalArgumentException("slope/spacing must be >= 0");
            if (!(minScale > 0f) || maxScale < minScale) throw new IllegalArgumentException("invalid scale range");
            if (jitter < 0f || jitter > 0.5f) throw new IllegalArgumentException("jitter must be in [0, 0.5]");
            if (prefabIds == null || prefabIds.length == 0) throw new IllegalArgumentException("at least one prefab id required");
            for (String id : prefabIds) if (id == null || id.isBlank()) throw new IllegalArgumentException("prefab id must not be blank");
            return this;
        }
    }

    public record ScatteredProp(String prefabId, float x, float y, float z, float rotationYDegrees, float scale) {
    }

    public List<ScatteredProp> scatter(TerrainData terrain, ScatterConfig config) {
        if (terrain == null) throw new IllegalArgumentException("terrain required");
        config.validate();
        if (config.targetCount == 0) return List.of();
        Random random = new Random(config.seed);
        int grid = Math.max(1, (int) Math.ceil(Math.sqrt(config.targetCount)));
        float cell = terrain.worldSize() / grid;
        List<ScatteredProp> props = new ArrayList<>();
        for (int gz = 0; gz < grid && props.size() < config.targetCount; gz++) {
            for (int gx = 0; gx < grid && props.size() < config.targetCount; gx++) {
                float jitterU = (random.nextFloat() * 2f - 1f) * config.jitter;
                float jitterV = (random.nextFloat() * 2f - 1f) * config.jitter;
                float u = Math.max(0.005f, Math.min(0.995f, ((gx + 0.5f) + jitterU) / grid));
                float v = Math.max(0.005f, Math.min(0.995f, ((gz + 0.5f) + jitterV) / grid));
                float rotation = random.nextFloat() * 360f;
                float scale = config.minScale + random.nextFloat() * (config.maxScale - config.minScale);
                String prefab = config.prefabIds[random.nextInt(config.prefabIds.length)];

                float height = terrain.sampleNormalized(u, v);
                float moisture = terrain.sampleMoisture(u, v);
                if (height < config.minHeight || height > config.maxHeight) continue;
                if (moisture < config.minMoisture || moisture > config.maxMoisture) continue;
                if (height < terrain.waterLevel() + 0.02f) continue;
                if (terrain.sampleSlope(u, v) > config.maxSlope) continue;
                float x = (u - 0.5f) * terrain.worldSize();
                float z = (v - 0.5f) * terrain.worldSize();
                if (config.minSpacing > 0f) {
                    boolean tooClose = false;
                    float minSq = config.minSpacing * config.minSpacing;
                    for (ScatteredProp existing : props) {
                        float dx = existing.x() - x;
                        float dz = existing.z() - z;
                        if (dx * dx + dz * dz < minSq) {
                            tooClose = true;
                            break;
                        }
                    }
                    if (tooClose) continue;
                }
                float y = height * terrain.heightScale();
                props.add(new ScatteredProp(prefab, x, y, z, rotation, scale));
            }
        }
        return List.copyOf(props);
    }
}
