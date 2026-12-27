package com.javablocks.core.math;

/** Local or global transform: translation, rotation (quaternion) and scale. */
public final class Transform3D {
    public final Vec3 position;
    public final Quat rotation;
    public final Vec3 scale;

    public Transform3D() {
        position = new Vec3();
        rotation = new Quat();
        scale = new Vec3(1f, 1f, 1f);
    }

    public Transform3D(Vec3 position, Quat rotation, Vec3 scale) {
        this.position = new Vec3(position);
        this.rotation = new Quat(rotation);
        this.scale = new Vec3(scale);
    }

    public Transform3D(Transform3D other) {
        this(other.position, other.rotation, other.scale);
    }

    public Transform3D identity() {
        position.set(0f, 0f, 0f);
        rotation.identity();
        scale.set(1f, 1f, 1f);
        return this;
    }

    public Transform3D set(Transform3D other) {
        position.set(other.position);
        rotation.set(other.rotation);
        scale.set(other.scale);
        return this;
    }

    public Transform3D setPosition(float x, float y, float z) {
        position.set(x, y, z);
        return this;
    }

    public Transform3D setRotationEuler(float pitch, float yaw, float roll) {
        rotation.setEulerAngles(pitch, yaw, roll);
        return this;
    }

    public Transform3D setScale(float x, float y, float z) {
        scale.set(x, y, z);
        return this;
    }

    public Transform3D setUniformScale(float s) {
        scale.set(s, s, s);
        return this;
    }

    /**
     * Composes {@code parent} with this local transform and writes into {@code out}.
     * Non-uniform scale combined with rotation is approximated (no shear decomposition).
     */
    public Transform3D combine(Transform3D parent, Transform3D out) {
        float sx = parent.scale.x * position.x;
        float sy = parent.scale.y * position.y;
        float sz = parent.scale.z * position.z;
        Vec3 scaled = new Vec3(sx, sy, sz);
        parent.rotation.rotate(scaled, scaled);
        float px = parent.position.x + scaled.x;
        float py = parent.position.y + scaled.y;
        float pz = parent.position.z + scaled.z;
        float rx = parent.rotation.x, ry = parent.rotation.y, rz = parent.rotation.z, rw = parent.rotation.w;
        float sx2 = parent.scale.x * scale.x;
        float sy2 = parent.scale.y * scale.y;
        float sz2 = parent.scale.z * scale.z;
        // Rotation: parent.rotation * local.rotation, computed before writing so parent and out may alias.
        float nx = rw * rotation.x + rx * rotation.w + ry * rotation.z - rz * rotation.y;
        float ny = rw * rotation.y - rx * rotation.z + ry * rotation.w + rz * rotation.x;
        float nz = rw * rotation.z + rx * rotation.y - ry * rotation.x + rz * rotation.w;
        float nw = rw * rotation.w - rx * rotation.x - ry * rotation.y - rz * rotation.z;
        out.position.set(px, py, pz);
        out.rotation.set(nx, ny, nz, nw).normalize();
        out.scale.set(sx2, sy2, sz2);
        return out;
    }

    /** Transforms a point from local space into this transform's parent space without allocating. */
    public Vec3 transformPoint(Vec3 point, Vec3 out) {
        float px = point.x * scale.x;
        float py = point.y * scale.y;
        float pz = point.z * scale.z;
        // q * p * q^-1, computed into locals so point/out may alias this.position or each other.
        float tx = 2f * (rotation.y * pz - rotation.z * py);
        float ty = 2f * (rotation.z * px - rotation.x * pz);
        float tz = 2f * (rotation.x * py - rotation.y * px);
        float rx = px + rotation.w * tx + (rotation.y * tz - rotation.z * ty);
        float ry = py + rotation.w * ty + (rotation.z * tx - rotation.x * tz);
        float rz = pz + rotation.w * tz + (rotation.x * ty - rotation.y * tx);
        return out.set(position.x + rx, position.y + ry, position.z + rz);
    }

    /** Copies this transform data. */
    public Transform3D cpy() {
        return new Transform3D(this);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Transform3D t)) return false;
        return position.equals(t.position) && rotation.equals(t.rotation) && scale.equals(t.scale);
    }

    @Override
    public int hashCode() {
        int result = position.hashCode();
        result = 31 * result + rotation.hashCode();
        result = 31 * result + scale.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "Transform3D{pos=" + position + ", rot=" + rotation + ", scale=" + scale + "}";
    }
}
