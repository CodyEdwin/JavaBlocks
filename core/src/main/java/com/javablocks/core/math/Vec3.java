package com.javablocks.core.math;

/** Mutable 3D vector used throughout JavaBlocks hot paths to avoid allocations. */
public final class Vec3 {
    public float x;
    public float y;
    public float z;

    public Vec3() {
    }

    public Vec3(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vec3(Vec3 other) {
        set(other);
    }

    public static Vec3 of(float x, float y, float z) {
        return new Vec3(x, y, z);
    }

    public static Vec3 zero() {
        return new Vec3(0f, 0f, 0f);
    }

    public static Vec3 one() {
        return new Vec3(1f, 1f, 1f);
    }

    public Vec3 set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vec3 set(Vec3 other) {
        this.x = other.x;
        this.y = other.y;
        this.z = other.z;
        return this;
    }

    public Vec3 add(Vec3 other) {
        x += other.x;
        y += other.y;
        z += other.z;
        return this;
    }

    public Vec3 add(float ax, float ay, float az) {
        x += ax;
        y += ay;
        z += az;
        return this;
    }

    public Vec3 sub(Vec3 other) {
        x -= other.x;
        y -= other.y;
        z -= other.z;
        return this;
    }

    public Vec3 sub(float ax, float ay, float az) {
        x -= ax;
        y -= ay;
        z -= az;
        return this;
    }

    public Vec3 mul(float scalar) {
        x *= scalar;
        y *= scalar;
        z *= scalar;
        return this;
    }

    public Vec3 mul(Vec3 other) {
        x *= other.x;
        y *= other.y;
        z *= other.z;
        return this;
    }

    public Vec3 addScaled(Vec3 other, float scalar) {
        x += other.x * scalar;
        y += other.y * scalar;
        z += other.z * scalar;
        return this;
    }

    public static Vec3 add(Vec3 a, Vec3 b, Vec3 out) {
        return out.set(a.x + b.x, a.y + b.y, a.z + b.z);
    }

    public static Vec3 sub(Vec3 a, Vec3 b, Vec3 out) {
        return out.set(a.x - b.x, a.y - b.y, a.z - b.z);
    }

    public static Vec3 cross(Vec3 a, Vec3 b, Vec3 out) {
        float cx = a.y * b.z - a.z * b.y;
        float cy = a.z * b.x - a.x * b.z;
        float cz = a.x * b.y - a.y * b.x;
        return out.set(cx, cy, cz);
    }

    public float dot(Vec3 other) {
        return x * other.x + y * other.y + z * other.z;
    }

    public float lengthSquared() {
        return x * x + y * y + z * z;
    }

    public float length() {
        return (float) Math.sqrt(lengthSquared());
    }

    public float distance(Vec3 other) {
        float dx = x - other.x;
        float dy = y - other.y;
        float dz = z - other.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Vec3 normalize() {
        float len = length();
        if (len > 1.0e-8f) {
            float inv = 1f / len;
            x *= inv;
            y *= inv;
            z *= inv;
        } else {
            x = y = z = 0f;
        }
        return this;
    }

    public Vec3 lerp(Vec3 target, float t) {
        x += (target.x - x) * t;
        y += (target.y - y) * t;
        z += (target.z - z) * t;
        return this;
    }

    public Vec3 cpy() {
        return new Vec3(this);
    }

    public boolean isFinite() {
        return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Vec3 other)) return false;
        return Float.compare(x, other.x) == 0 && Float.compare(y, other.y) == 0 && Float.compare(z, other.z) == 0;
    }

    @Override
    public int hashCode() {
        int result = Float.hashCode(x);
        result = 31 * result + Float.hashCode(y);
        result = 31 * result + Float.hashCode(z);
        return result;
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ", " + z + ")";
    }
}
