package com.javablocks.core.math;

/** Ray with a normalized direction. */
public final class Ray {
    public final Vec3 origin;
    public final Vec3 direction;

    public Ray() {
        this(new Vec3(), new Vec3(0f, 0f, -1f));
    }

    public Ray(Vec3 origin, Vec3 direction) {
        this.origin = new Vec3(origin);
        this.direction = new Vec3(direction).normalize();
    }

    public Vec3 pointAt(float t, Vec3 out) {
        return out.set(origin.x + direction.x * t, origin.y + direction.y * t, origin.z + direction.z * t);
    }

    /**
     * Slab test. Returns the nearest non-negative hit distance in {@code outT[0]} and true on hit.
     */
    public boolean intersectAABB(AABB box, float maxDistance, float[] outT) {
        float tMin = 0f;
        float tMax = maxDistance;
        // X slab
        if (Math.abs(direction.x) < 1.0e-8f) {
            if (origin.x < box.min.x || origin.x > box.max.x) return false;
        } else {
            float inv = 1f / direction.x;
            float t1 = (box.min.x - origin.x) * inv;
            float t2 = (box.max.x - origin.x) * inv;
            if (t1 > t2) { float tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }
        // Y slab
        if (Math.abs(direction.y) < 1.0e-8f) {
            if (origin.y < box.min.y || origin.y > box.max.y) return false;
        } else {
            float inv = 1f / direction.y;
            float t1 = (box.min.y - origin.y) * inv;
            float t2 = (box.max.y - origin.y) * inv;
            if (t1 > t2) { float tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }
        // Z slab
        if (Math.abs(direction.z) < 1.0e-8f) {
            if (origin.z < box.min.z || origin.z > box.max.z) return false;
        } else {
            float inv = 1f / direction.z;
            float t1 = (box.min.z - origin.z) * inv;
            float t2 = (box.max.z - origin.z) * inv;
            if (t1 > t2) { float tmp = t1; t1 = t2; t2 = tmp; }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return false;
        }
        if (outT != null && outT.length > 0) outT[0] = tMin;
        return true;
    }

    /** Intersects a sphere centered at {@code center}; writes nearest hit distance to {@code outT[0]}. */
    public boolean intersectSphere(Vec3 center, float radius, float maxDistance, float[] outT) {
        float ox = origin.x - center.x;
        float oy = origin.y - center.y;
        float oz = origin.z - center.z;
        float b = ox * direction.x + oy * direction.y + oz * direction.z;
        float c = ox * ox + oy * oy + oz * oz - radius * radius;
        float disc = b * b - c;
        if (disc < 0f) return false;
        float sq = (float) Math.sqrt(disc);
        float t = -b - sq;
        if (t < 0f) t = -b + sq;
        if (t < 0f || t > maxDistance) return false;
        if (outT != null && outT.length > 0) outT[0] = t;
        return true;
    }
}
