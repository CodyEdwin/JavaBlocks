package com.javablocks.core.math;

/** Axis-aligned bounding box used for culling, picking and physics broadphase. */
public final class AABB {
    public final Vec3 min;
    public final Vec3 max;

    public AABB() {
        this(0f, 0f, 0f, 0f, 0f, 0f);
    }

    public AABB(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        min = new Vec3(minX, minY, minZ);
        max = new Vec3(maxX, maxY, maxZ);
    }

    public AABB(Vec3 min, Vec3 max) {
        this.min = new Vec3(min);
        this.max = new Vec3(max);
    }

    public static AABB fromCenterExtents(Vec3 center, Vec3 halfExtents) {
        return new AABB(center.x - halfExtents.x, center.y - halfExtents.y, center.z - halfExtents.z,
                center.x + halfExtents.x, center.y + halfExtents.y, center.z + halfExtents.z);
    }

    public AABB set(AABB other) {
        min.set(other.min);
        max.set(other.max);
        return this;
    }

    public AABB set(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        min.set(minX, minY, minZ);
        max.set(maxX, maxY, maxZ);
        return this;
    }

    public AABB addPoint(Vec3 p) {
        min.x = Math.min(min.x, p.x);
        min.y = Math.min(min.y, p.y);
        min.z = Math.min(min.z, p.z);
        max.x = Math.max(max.x, p.x);
        max.y = Math.max(max.y, p.y);
        max.z = Math.max(max.z, p.z);
        return this;
    }

    public Vec3 center(Vec3 out) {
        return out.set((min.x + max.x) * 0.5f, (min.y + max.y) * 0.5f, (min.z + max.z) * 0.5f);
    }

    public Vec3 extents(Vec3 out) {
        return out.set((max.x - min.x) * 0.5f, (max.y - min.y) * 0.5f, (max.z - min.z) * 0.5f);
    }

    public boolean intersects(AABB o) {
        return min.x <= o.max.x && max.x >= o.min.x
                && min.y <= o.max.y && max.y >= o.min.y
                && min.z <= o.max.z && max.z >= o.min.z;
    }

    public boolean contains(Vec3 p) {
        return p.x >= min.x && p.x <= max.x && p.y >= min.y && p.y <= max.y && p.z >= min.z && p.z <= max.z;
    }

    public AABB expand(float amount) {
        min.sub(amount, amount, amount);
        max.add(amount, amount, amount);
        return this;
    }

    public AABB cpy() {
        return new AABB(min, max);
    }

    @Override
    public String toString() {
        return "AABB{min=" + min + ", max=" + max + "}";
    }
}
