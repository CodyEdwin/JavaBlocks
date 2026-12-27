package com.javablocks.core.physics;

import com.javablocks.core.math.AABB;

/**
 * Water or fluid volume for buoyancy simulations. Density is relative to water: 1.0 makes a fully
 * submerged unit-mass body neutrally buoyant, values above 1 float, below 1 sink.
 */
public final class FluidVolume {
    public final AABB bounds = new AABB();
    public float density = 1f;
    public float linearDrag = 2.5f;
    public float waveHeight = 0f;
    public float waveFrequency = 1.2f;
    public float waveSpeed = 2f;

    public FluidVolume(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        bounds.set(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public float surfaceHeight(float x, float z, float time) {
        if (waveHeight == 0f) return bounds.max.y;
        return bounds.max.y + (float) Math.sin(x * 0.35f + z * 0.22f + time * waveSpeed) * waveHeight
                + (float) Math.cos(z * 0.5f - time * waveSpeed * 0.7f) * waveHeight * 0.4f;
    }
}
