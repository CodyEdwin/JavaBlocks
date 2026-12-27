package com.javablocks.modelcreator.format;

/** Immutable 3-component float vector used for positions, Euler rotations (degrees) and scales. */
public record Vec3(float x, float y, float z) {
    public static final Vec3 ZERO = new Vec3(0f, 0f, 0f);
    public static final Vec3 ONE = new Vec3(1f, 1f, 1f);

    public Vec3 {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
            throw new IllegalArgumentException("vector components must be finite");
        }
    }
}
