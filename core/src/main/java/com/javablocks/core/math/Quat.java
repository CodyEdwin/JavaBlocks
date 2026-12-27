package com.javablocks.core.math;

/** Right-handed unit quaternion using Hamilton convention (x, y, z, w). */
public final class Quat {
    public float x;
    public float y;
    public float z;
    public float w;

    public Quat() {
        identity();
    }

    public Quat(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    public Quat(Quat other) {
        set(other);
    }

    public static Quat identityCopy() {
        return new Quat(0f, 0f, 0f, 1f);
    }

    public Quat identity() {
        x = y = z = 0f;
        w = 1f;
        return this;
    }

    public Quat set(Quat other) {
        x = other.x;
        y = other.y;
        z = other.z;
        w = other.w;
        return this;
    }

    public Quat set(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
        return this;
    }

    public Quat setFromAxisAngle(Vec3 axis, float degrees) {
        float half = (float) Math.toRadians(degrees) * 0.5f;
        float s = (float) Math.sin(half);
        Vec3 n = axis.cpy().normalize();
        x = n.x * s;
        y = n.y * s;
        z = n.z * s;
        w = (float) Math.cos(half);
        return this;
    }

    /**
     * Sets rotation from Tait-Bryan Euler angles in degrees using Y (yaw) * X (pitch) * Z (roll).
     * This matches the orientation used by the JavaBlocks editor and camera controls.
     */
    public Quat setEulerAngles(float pitchDeg, float yawDeg, float rollDeg) {
        Quat qx = new Quat().setFromAxisAngle(new Vec3(1, 0, 0), pitchDeg);
        Quat qy = new Quat().setFromAxisAngle(new Vec3(0, 1, 0), yawDeg);
        Quat qz = new Quat().setFromAxisAngle(new Vec3(0, 0, 1), rollDeg);
        set(qy).mul(qx).mul(qz).normalize();
        return this;
    }

    public Quat mul(Quat r) {
        float nx = w * r.x + x * r.w + y * r.z - z * r.y;
        float ny = w * r.y - x * r.z + y * r.w + z * r.x;
        float nz = w * r.z + x * r.y - y * r.x + z * r.w;
        float nw = w * r.w - x * r.x - y * r.y - z * r.z;
        x = nx;
        y = ny;
        z = nz;
        w = nw;
        return this;
    }

    public static Quat mul(Quat a, Quat b, Quat out) {
        out.set(a);
        return out.mul(b);
    }

    public Quat conjugate() {
        x = -x;
        y = -y;
        z = -z;
        return this;
    }

    public Quat normalize() {
        float len = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (len > 1.0e-8f) {
            float inv = 1f / len;
            x *= inv;
            y *= inv;
            z *= inv;
            w *= inv;
        } else {
            identity();
        }
        return this;
    }

    /** Rotates {@code v} by this quaternion and stores the result in {@code out}. */
    public Vec3 rotate(Vec3 v, Vec3 out) {
        float vx = v.x, vy = v.y, vz = v.z;
        float tx = 2f * (y * vz - z * vy);
        float ty = 2f * (z * vx - x * vz);
        float tz = 2f * (x * vy - y * vx);
        out.x = vx + w * tx + (y * tz - z * ty);
        out.y = vy + w * ty + (z * tx - x * tz);
        out.z = vz + w * tz + (x * ty - y * tx);
        return out;
    }

    public Vec3 rotate(Vec3 v) {
        return rotate(v, new Vec3());
    }

    public Quat slerp(Quat target, float t) {
        float cos = x * target.x + y * target.y + z * target.z + w * target.w;
        float sign = 1f;
        if (cos < 0f) {
            cos = -cos;
            sign = -1f;
        }
        float k0;
        float k1;
        if (cos > 0.9995f) {
            k0 = 1f - t;
            k1 = t;
        } else {
            float angle = (float) Math.acos(Math.min(1f, cos));
            float sin = (float) Math.sin(angle);
            k0 = (float) Math.sin((1f - t) * angle) / sin;
            k1 = (float) Math.sin(t * angle) / sin;
        }
        float nx = x * k0 + target.x * sign * k1;
        float ny = y * k0 + target.y * sign * k1;
        float nz = z * k0 + target.z * sign * k1;
        float nw = w * k0 + target.w * sign * k1;
        return set(nx, ny, nz, nw).normalize();
    }

    public boolean isFinite() {
        return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z) && Float.isFinite(w);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Quat q)) return false;
        return Float.compare(x, q.x) == 0 && Float.compare(y, q.y) == 0
                && Float.compare(z, q.z) == 0 && Float.compare(w, q.w) == 0;
    }

    @Override
    public int hashCode() {
        int result = Float.hashCode(x);
        result = 31 * result + Float.hashCode(y);
        result = 31 * result + Float.hashCode(z);
        result = 31 * result + Float.hashCode(w);
        return result;
    }

    @Override
    public String toString() {
        return "Quat(" + x + ", " + y + ", " + z + ", " + w + ")";
    }
}
