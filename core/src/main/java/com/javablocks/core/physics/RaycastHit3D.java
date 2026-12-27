package com.javablocks.core.physics;

/** Result of a 3D ray query against rigid bodies. */
public record RaycastHit3D(boolean hit, PhysicsBody3D body, float distance, float x, float y, float z,
                           float normalX, float normalY, float normalZ) {
    public static RaycastHit3D miss() {
        return new RaycastHit3D(false, null, Float.POSITIVE_INFINITY, 0f, 0f, 0f, 0f, 0f, 0f);
    }
}
