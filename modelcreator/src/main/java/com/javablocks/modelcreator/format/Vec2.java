package com.javablocks.modelcreator.format;

/** Immutable 2D point used by extrude polygons (x,y) and lathe profiles (radius,y). */
public record Vec2(float x, float y) {
    public Vec2 {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("2D point components must be finite");
        }
    }
}
